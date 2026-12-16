//! Rebuilt social layer: profiles, chat and typing for GVAN networks.
//!
//! The old implementation mixed these messages into iroh-gossip and the
//! presence tracker, relied on gossip neighbours forming across carrier NATs,
//! and rejected profiles through a fragile host/guest role check. This module
//! is deliberately self-contained:
//!
//! * every payload is a signed, bounded, version-2 CBOR value;
//! * payloads travel over the already-authenticated member mesh connection
//!   (length-prefixed streams), never over iroh-gossip;
//! * the receiver authenticates the sender from the mesh connection itself and
//!   checks roster membership, so a profile/chat cannot be forged;
//! * [`SocialBook`] keeps the latest remote profile per member and a bounded
//!   in-memory chat history for replaying to members that reconnect.

use std::collections::{HashMap, HashSet, VecDeque};

use ed25519_dalek::{Signature, Signer, SigningKey, VerifyingKey};
use serde::{Deserialize, Serialize};

use crate::roster::Id;

const SOCIAL_DOMAIN: &str = "gvan-social-v2";
pub const MAX_CHAT_TEXT: usize = 2000;
/// Prefix for an inline chat photo: the rest of the text is a base64 JPEG.
pub const CHAT_MEDIA_PREFIX: &str = "\u{1}GVANIMG\u{1}";
/// Photos are much larger than text; cap the whole encoded message.
pub const MAX_CHAT_MEDIA_TEXT: usize = 90_000;
pub const MAX_CHAT_HISTORY: usize = 100;
pub const MAX_PROFILE_NAME: usize = 32;
pub const MAX_PROFILE_BIO: usize = 120;
pub const MAX_PROFILE_AVATAR_BYTES: usize = 16 * 1024;

/// Locally saved profile. Host/Guest is never stored here: it is derived from
/// the member's roster address when displayed.
#[derive(Clone, Debug, Default, PartialEq, Eq)]
pub struct LocalProfile {
    pub display_name: String,
    pub bio: String,
    pub avatar: Option<Vec<u8>>,
    pub revision: u64,
}

/// A signed profile card sent to current network members.
#[derive(Clone, Debug, Serialize, Deserialize, PartialEq, Eq)]
pub struct ProfileCard {
    pub network_id: Id,
    pub node_id: Id,
    pub display_name: String,
    #[serde(default)]
    pub bio: String,
    #[serde(default)]
    pub avatar: Option<Vec<u8>>,
    pub revision: u64,
    pub ts: u64,
    pub signature: Vec<u8>,
}

impl ProfileCard {
    #[allow(clippy::too_many_arguments)]
    pub fn signed(
        network_id: Id,
        key: &SigningKey,
        display_name: String,
        bio: String,
        avatar: Option<Vec<u8>>,
        revision: u64,
        ts: u64,
    ) -> Self {
        let node_id = key.verifying_key().to_bytes();
        let bytes = social_signing_bytes(&ProfileView {
            kind: "profile",
            network_id: &network_id,
            node_id: &node_id,
            display_name: &display_name,
            bio: &bio,
            avatar: &avatar,
            revision,
            ts,
        });
        let sig = key.sign(&bytes);
        Self {
            network_id,
            node_id,
            display_name,
            bio,
            avatar,
            revision,
            ts,
            signature: sig.to_bytes().to_vec(),
        }
    }

    pub fn verify(&self, network_id: &Id) -> bool {
        if &self.network_id != network_id
            || self.revision == 0
            || self.display_name.trim().is_empty()
            || self.display_name.chars().count() > MAX_PROFILE_NAME
            || self.bio.chars().count() > MAX_PROFILE_BIO
            || self
                .avatar
                .as_ref()
                .is_some_and(|a| a.len() > MAX_PROFILE_AVATAR_BYTES)
        {
            return false;
        }
        verify_sig(
            &self.node_id,
            &self.signature,
            &social_signing_bytes(&ProfileView {
                kind: "profile",
                network_id: &self.network_id,
                node_id: &self.node_id,
                display_name: &self.display_name,
                bio: &self.bio,
                avatar: &self.avatar,
                revision: self.revision,
                ts: self.ts,
            }),
        )
    }
}

#[derive(Serialize)]
struct ProfileView<'a> {
    kind: &'static str,
    network_id: &'a Id,
    node_id: &'a Id,
    display_name: &'a str,
    bio: &'a str,
    avatar: &'a Option<Vec<u8>>,
    revision: u64,
    ts: u64,
}

fn social_signing_bytes(view: &ProfileView<'_>) -> Vec<u8> {
    #[derive(Serialize)]
    struct SignedView<'a> {
        domain: &'static str,
        kind: &'static str,
        network_id: &'a Id,
        node_id: &'a Id,
        display_name: &'a str,
        bio: &'a str,
        avatar: &'a Option<Vec<u8>>,
        revision: u64,
        ts: u64,
    }
    let mut buf = Vec::new();
    ciborium::into_writer(
        &SignedView {
            domain: SOCIAL_DOMAIN,
            kind: view.kind,
            network_id: view.network_id,
            node_id: view.node_id,
            display_name: view.display_name,
            bio: view.bio,
            avatar: view.avatar,
            revision: view.revision,
            ts: view.ts,
        },
        &mut buf,
    )
    .expect("serialize social signing view");
    buf
}

#[derive(Serialize)]
struct TextSigningView<'a> {
    kind: &'static str,
    network_id: &'a Id,
    node_id: &'a Id,
    display_name: &'a str,
    text: &'a str,
    reply_to: &'a str,
    ts: u64,
}

fn text_signing_bytes(view: &TextSigningView<'_>) -> Vec<u8> {
    #[derive(Serialize)]
    struct SignedView<'a> {
        domain: &'static str,
        kind: &'static str,
        network_id: &'a Id,
        node_id: &'a Id,
        display_name: &'a str,
        text: &'a str,
        reply_to: &'a str,
        ts: u64,
    }
    let mut buf = Vec::new();
    ciborium::into_writer(
        &SignedView {
            domain: SOCIAL_DOMAIN,
            kind: view.kind,
            network_id: view.network_id,
            node_id: view.node_id,
            display_name: view.display_name,
            text: view.text,
            reply_to: view.reply_to,
            ts: view.ts,
        },
        &mut buf,
    )
    .expect("serialize chat signing view");
    buf
}

#[derive(Serialize)]
struct TypingSigningView<'a> {
    kind: &'static str,
    network_id: &'a Id,
    node_id: &'a Id,
    display_name: &'a str,
    typing: bool,
    ts: u64,
}

fn typing_signing_bytes(view: &TypingSigningView<'_>) -> Vec<u8> {
    #[derive(Serialize)]
    struct SignedView<'a> {
        domain: &'static str,
        kind: &'static str,
        network_id: &'a Id,
        node_id: &'a Id,
        display_name: &'a str,
        typing: bool,
        ts: u64,
    }
    let mut buf = Vec::new();
    ciborium::into_writer(
        &SignedView {
            domain: SOCIAL_DOMAIN,
            kind: view.kind,
            network_id: view.network_id,
            node_id: view.node_id,
            display_name: view.display_name,
            typing: view.typing,
            ts: view.ts,
        },
        &mut buf,
    )
    .expect("serialize typing signing view");
    buf
}

fn verify_sig(node_id: &Id, signature: &[u8], bytes: &[u8]) -> bool {
    let Ok(sig): Result<[u8; 64], _> = signature.try_into() else {
        return false;
    };
    let Ok(vk) = VerifyingKey::from_bytes(node_id) else {
        return false;
    };
    vk.verify_strict(bytes, &Signature::from_bytes(&sig)).is_ok()
}

/// A signed text-only chat message. Messages are intentionally text only.
#[derive(Clone, Debug, Serialize, Deserialize, PartialEq, Eq)]
pub struct ChatText {
    pub network_id: Id,
    pub node_id: Id,
    pub display_name: String,
    pub text: String,
    /// Quoted message this one answers, if any. Signed along with the text.
    #[serde(default)]
    pub reply_to: Option<ChatQuote>,
    pub ts: u64,
    pub signature: Vec<u8>,
}

/// A short excerpt of the message being replied to, carried inside
/// [`ChatText`] so every member renders the same quote.
#[derive(Clone, Debug, Serialize, Deserialize, PartialEq, Eq, Default)]
pub struct ChatQuote {
    pub sender: String,
    pub text: String,
}

pub const MAX_CHAT_QUOTE: usize = 240;

fn quote_signing_text(reply_to: &Option<ChatQuote>) -> String {
    match reply_to {
        Some(q) => format!("{}\u{1f}{}", q.sender, q.text),
        None => String::new(),
    }
}

impl ChatText {
    pub fn signed(
        network_id: Id,
        key: &SigningKey,
        display_name: String,
        text: String,
        reply_to: Option<ChatQuote>,
        ts: u64,
    ) -> Self {
        let node_id = key.verifying_key().to_bytes();
        let quote = quote_signing_text(&reply_to);
        let sig = key.sign(&text_signing_bytes(&TextSigningView {
            kind: "chat",
            network_id: &network_id,
            node_id: &node_id,
            display_name: &display_name,
            text: &text,
            reply_to: &quote,
            ts,
        }));
        Self {
            network_id,
            node_id,
            display_name,
            text,
            reply_to,
            ts,
            signature: sig.to_bytes().to_vec(),
        }
    }

    pub fn verify(&self, network_id: &Id) -> bool {
        if &self.network_id != network_id
            || self.display_name.trim().is_empty()
            || self.display_name.chars().count() > MAX_PROFILE_NAME
            || self.text.trim().is_empty()
            || self.text.chars().count()
                > if self.text.starts_with(CHAT_MEDIA_PREFIX) {
                    MAX_CHAT_MEDIA_TEXT
                } else {
                    MAX_CHAT_TEXT
                }
        {
            return false;
        }
        if let Some(q) = &self.reply_to {
            if q.sender.chars().count() > MAX_PROFILE_NAME
                || q.text.trim().is_empty()
                || q.text.chars().count() > MAX_CHAT_QUOTE
            {
                return false;
            }
        }
        let quote = quote_signing_text(&self.reply_to);
        verify_sig(
            &self.node_id,
            &self.signature,
            &text_signing_bytes(&TextSigningView {
                kind: "chat",
                network_id: &self.network_id,
                node_id: &self.node_id,
                display_name: &self.display_name,
                text: &self.text,
                reply_to: &quote,
                ts: self.ts,
            }),
        )
    }
}

/// A signed, ephemeral typing indicator. Never stored as chat history.
#[derive(Clone, Debug, Serialize, Deserialize, PartialEq, Eq)]
pub struct TypingState {
    pub network_id: Id,
    pub node_id: Id,
    pub display_name: String,
    pub typing: bool,
    pub ts: u64,
    pub signature: Vec<u8>,
}

impl TypingState {
    pub fn signed(
        network_id: Id,
        key: &SigningKey,
        display_name: String,
        typing: bool,
        ts: u64,
    ) -> Self {
        let node_id = key.verifying_key().to_bytes();
        let sig = key.sign(&typing_signing_bytes(&TypingSigningView {
            kind: "typing",
            network_id: &network_id,
            node_id: &node_id,
            display_name: &display_name,
            typing,
            ts,
        }));
        Self {
            network_id,
            node_id,
            display_name,
            typing,
            ts,
            signature: sig.to_bytes().to_vec(),
        }
    }

    pub fn verify(&self, network_id: &Id) -> bool {
        if &self.network_id != network_id
            || self.display_name.trim().is_empty()
            || self.display_name.chars().count() > MAX_PROFILE_NAME
        {
            return false;
        }
        verify_sig(
            &self.node_id,
            &self.signature,
            &typing_signing_bytes(&TypingSigningView {
                kind: "typing",
                network_id: &self.network_id,
                node_id: &self.node_id,
                display_name: &self.display_name,
                typing: self.typing,
                ts: self.ts,
            }),
        )
    }
}

/// A signed "delete this message for everyone" tombstone. Any current member may
/// delete any chat message: chat is a shared room, not an inbox. The target is
/// identified by its author and signing timestamp (unique per author).
#[derive(Clone, Debug, Serialize, Deserialize, PartialEq, Eq)]
pub struct ChatDelete {
    pub network_id: Id,
    /// The member who asked for the deletion.
    pub node_id: Id,
    /// Author of the message being removed.
    pub target_node: Id,
    /// Signing timestamp of the message being removed.
    pub target_ts: u64,
    pub ts: u64,
    pub signature: Vec<u8>,
}

impl ChatDelete {
    pub fn signed(
        network_id: Id,
        key: &SigningKey,
        target_node: Id,
        target_ts: u64,
        ts: u64,
    ) -> Self {
        let node_id = key.verifying_key().to_bytes();
        let sig = key.sign(&text_signing_bytes(&TextSigningView {
            kind: "chatdel",
            network_id: &network_id,
            node_id: &node_id,
            display_name: "",
            text: &data_encoding::HEXLOWER.encode(&target_node),
            reply_to: "",
            ts,
        }));
        Self {
            network_id,
            node_id,
            target_node,
            target_ts,
            ts,
            signature: sig.to_bytes().to_vec(),
        }
    }

    pub fn verify(&self, network_id: &Id) -> bool {
        if &self.network_id != network_id {
            return false;
        }
        verify_sig(
            &self.node_id,
            &self.signature,
            &text_signing_bytes(&TextSigningView {
                kind: "chatdel",
                network_id: &self.network_id,
                node_id: &self.node_id,
                display_name: "",
                text: &data_encoding::HEXLOWER.encode(&self.target_node),
                reply_to: "",
                ts: self.ts,
            }),
        )
    }
}

/// Frames exchanged on the dedicated social control stream of a mesh connection.
#[derive(Clone, Debug, Serialize, Deserialize)]
pub enum SocialFrame {
    /// A member's current profile card.
    Profile(ProfileCard),
    /// One chat message.
    Chat(ChatText),
    /// Typing state (ephemeral).
    Typing(TypingState),
    /// Bounded chat backlog replayed when a mesh connection comes up.
    History(Vec<ChatText>),
    /// One delete-for-everyone tombstone.
    Delete(ChatDelete),
    /// Bounded tombstone backlog replayed with the history, so a member that was
    /// offline during a deletion doesn't resurrect the message on reconnect.
    Deletes(Vec<ChatDelete>),
    /// "Please send me your profile" — sent when a mesh connection comes up.
    SyncRequest,
    #[serde(other)]
    Unknown,
}

#[derive(Clone, Debug)]
pub struct KnownProfile {
    pub display_name: String,
    pub bio: String,
    pub avatar: Option<Vec<u8>>,
    pub revision: u64,
}

/// Per-engine social state: remote profiles, duplicate-chat guard and a
/// bounded history replayed to newly connected members.
#[derive(Default)]
pub struct SocialBook {
    profiles: HashMap<Id, KnownProfile>,
    seen_chat: HashSet<(Id, u64, String)>,
    history: VecDeque<ChatText>,
    /// (author, ts) of messages deleted for everyone, so a late replay can't
    /// bring them back.
    deleted: HashSet<(Id, u64)>,
    /// The tombstones themselves, replayed with the history on reconnect.
    tombstones: VecDeque<ChatDelete>,
}

impl SocialBook {
    pub fn record_profile(&mut self, card: &ProfileCard) -> bool {
        if let Some(existing) = self.profiles.get(&card.node_id) {
            if card.revision <= existing.revision {
                return false;
            }
        }
        let next = KnownProfile {
            display_name: card.display_name.trim().to_string(),
            bio: card.bio.trim().to_string(),
            avatar: card.avatar.clone(),
            revision: card.revision,
        };
        let changed = self.profiles.get(&card.node_id).map_or(true, |old| {
            old.display_name != next.display_name
                || old.bio != next.bio
                || old.avatar != next.avatar
        });
        self.profiles.insert(card.node_id, next);
        changed
    }

    pub fn profile(&self, id: &Id) -> Option<&KnownProfile> {
        self.profiles.get(id)
    }

    /// Returns true when this chat message has not been seen before. Accepted
    /// messages are appended to the bounded history.
    pub fn accept_chat(&mut self, chat: &ChatText) -> bool {
        if self.deleted.contains(&(chat.node_id, chat.ts)) {
            return false;
        }
        if self.seen_chat.len() > 1024 {
            self.seen_chat.clear();
        }
        let key = (chat.node_id, chat.ts, chat.text.clone());
        if !self.seen_chat.insert(key) {
            return false;
        }
        self.history.push_back(chat.clone());
        while self.history.len() > MAX_CHAT_HISTORY {
            self.history.pop_front();
        }
        true
    }

    pub fn history(&self) -> Vec<ChatText> {
        self.history.iter().cloned().collect()
    }

    /// Record a delete-for-everyone tombstone. Returns true the first time this
    /// target is seen (so the UI removes the message); the message itself is
    /// dropped from the replay history either way.
    pub fn accept_delete(&mut self, del: &ChatDelete) -> bool {
        let target = (del.target_node, del.target_ts);
        self.history
            .retain(|m| !(m.node_id == del.target_node && m.ts == del.target_ts));
        if !self.deleted.insert(target) {
            return false;
        }
        if self.tombstones.len() >= MAX_CHAT_HISTORY {
            self.tombstones.pop_front();
        }
        self.tombstones.push_back(del.clone());
        true
    }

    pub fn deletes(&self) -> Vec<ChatDelete> {
        self.tombstones.iter().cloned().collect()
    }

    /// Drop remote-only state when a network is (re)activated. Peer profiles are
    /// re-requested immediately on every new mesh connection.
    pub fn clear_remote(&mut self) {
        self.profiles.clear();
        self.seen_chat.clear();
        self.history.clear();
        self.deleted.clear();
        self.tombstones.clear();
    }
}

/// Return a signing key's public id (small helper for tests/engine).
pub fn node_id_of(key: &SigningKey) -> Id {
    key.verifying_key().to_bytes()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn key(seed: u8) -> SigningKey {
        SigningKey::from_bytes(&[seed; 32])
    }

    #[test]
    fn profile_signs_verifies_and_rejects_tampering() {
        let net = [7u8; 32];
        let mut p = ProfileCard::signed(
            net,
            &key(1),
            "Sham".into(),
            "Bio".into(),
            Some(vec![1, 2, 3]),
            1,
            10,
        );
        assert!(p.verify(&net));
        p.display_name = "forged".into();
        assert!(!p.verify(&net));
        let mut p = ProfileCard::signed(net, &key(1), "Sham".into(), "Bio".into(), None, 1, 10);
        p.bio = "forged bio".into();
        assert!(!p.verify(&net));
    }

    #[test]
    fn profile_bounds_are_enforced() {
        let net = [7u8; 32];
        assert!(!ProfileCard::signed(
            net,
            &key(1),
            "x".repeat(MAX_PROFILE_NAME + 1),
            String::new(),
            None,
            1,
            10
        )
        .verify(&net));
        assert!(!ProfileCard::signed(
            net,
            &key(1),
            "ok".into(),
            String::new(),
            Some(vec![0; MAX_PROFILE_AVATAR_BYTES + 1]),
            1,
            10
        )
        .verify(&net));
        assert!(!ProfileCard::signed(
            net,
            &key(1),
            "ok".into(),
            "x".repeat(MAX_PROFILE_BIO + 1),
            None,
            1,
            10
        )
        .verify(&net));
    }

    #[test]
    fn chat_and_typing_signatures_verify_and_reject_forgery() {
        let net = [3u8; 32];
        let k = key(9);
        let msg = ChatText::signed(net, &k, "Alice".into(), "Hello group".into(), None, 42);
        assert!(msg.verify(&net));
        let typing = TypingState::signed(net, &k, "Alice".into(), true, 43);
        assert!(typing.verify(&net));
        assert!(!msg.verify(&[4u8; 32]));
        assert!(!typing.verify(&[4u8; 32]));

        let mut tampered = msg.clone();
        tampered.text = "Forged".into();
        assert!(!tampered.verify(&net));
        let mut forged = typing;
        forged.node_id = key(10).verifying_key().to_bytes();
        assert!(!forged.verify(&net));
    }

    #[test]
    fn chat_reply_quote_is_signed_and_bounded() {
        let net = [3u8; 32];
        let k = key(9);
        let quote = ChatQuote {
            sender: "Bob".into(),
            text: "original".into(),
        };
        let msg = ChatText::signed(
            net,
            &k,
            "Alice".into(),
            "answer".into(),
            Some(quote.clone()),
            42,
        );
        assert!(msg.verify(&net));
        let mut tampered = msg.clone();
        tampered.reply_to = Some(ChatQuote {
            sender: "Bob".into(),
            text: "forged".into(),
        });
        assert!(!tampered.verify(&net));
        let mut dropped = msg;
        dropped.reply_to = None;
        assert!(!dropped.verify(&net));
        let huge = ChatText::signed(
            net,
            &k,
            "Alice".into(),
            "answer".into(),
            Some(ChatQuote {
                sender: "Bob".into(),
                text: "x".repeat(MAX_CHAT_QUOTE + 1),
            }),
            43,
        );
        assert!(!huge.verify(&net));
    }

    #[test]
    fn chat_media_payloads_are_allowed_up_to_the_media_limit() {
        let net = [3u8; 32];
        let k = key(9);
        let photo = format!("{CHAT_MEDIA_PREFIX}{}", "A".repeat(1000));
        assert!(ChatText::signed(net, &k, "Alice".into(), photo.clone(), None, 42).verify(&net));
        let too_big = format!(
            "{CHAT_MEDIA_PREFIX}{}",
            "A".repeat(MAX_CHAT_MEDIA_TEXT + 1)
        );
        assert!(!ChatText::signed(net, &k, "Alice".into(), too_big, None, 42).verify(&net));
        assert!(!ChatText::signed(net, &k, "Alice".into(), CHAT_MEDIA_PREFIX.into(), None, 42).verify(&net));
    }

    #[test]
    fn chat_bounds_reject_empty_and_oversized_payloads() {
        let net = [3u8; 32];
        let k = key(9);
        assert!(!ChatText::signed(net, &k, "Alice".into(), "   ".into(), None, 42).verify(&net));
        assert!(
            !ChatText::signed(
                net,
                &k,
                "Alice".into(),
                "x".repeat(MAX_CHAT_TEXT + 1),
                None,
                42
            )
            .verify(&net)
        );
        assert!(!ChatText::signed(net, &k, " ".into(), "Hello".into(), None, 42).verify(&net));
        assert!(!TypingState::signed(net, &k, " ".into(), true, 42).verify(&net));
    }

    #[test]
    fn book_keeps_newest_profile_and_dedupes_chat() {
        let net = [5u8; 32];
        let k = key(2);
        let id = node_id_of(&k);
        let mut book = SocialBook::default();
        let p1 = ProfileCard::signed(net, &k, "New".into(), "bio".into(), None, 20, 10);
        let p0 = ProfileCard::signed(net, &k, "Old".into(), "bio".into(), None, 10, 10);
        assert!(book.record_profile(&p1));
        assert!(!book.record_profile(&p0));
        assert_eq!(book.profile(&id).unwrap().display_name, "New");

        let msg = ChatText::signed(net, &k, "Alice".into(), "hi".into(), None, 42);
        assert!(book.accept_chat(&msg));
        assert!(!book.accept_chat(&msg));
        assert_eq!(book.history().len(), 1);
    }

    #[test]
    fn frame_roundtrips_through_cbor() {
        let net = [5u8; 32];
        let frame = SocialFrame::Chat(ChatText::signed(
            net,
            &key(2),
            "Alice".into(),
            "hello".into(),
            None,
            1,
        ));
        let mut buf = Vec::new();
        ciborium::into_writer(&frame, &mut buf).unwrap();
        let decoded: SocialFrame = ciborium::from_reader(buf.as_slice()).unwrap();
        match decoded {
            SocialFrame::Chat(c) => assert_eq!(c.text, "hello"),
            other => panic!("unexpected frame: {other:?}"),
        }
    }
}
