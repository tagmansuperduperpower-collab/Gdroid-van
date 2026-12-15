//! Replication of the signed roster ([`crate::roster`]) over an **iroh-docs**
//! multi-writer document.
//!
//! Each signed [`Entry`] is stored under a content-addressed key (`e/<id>`), so
//! entries never overwrite one another — the document is an append-only *set* of
//! entries that every member's node folds into the same [`Roster`] via the role
//! rules. iroh-docs handles the actual multi-writer sync/merge across the mesh;
//! this module is just the (serialize → put) / (get → deserialize → fold) glue.
//!
//! Security still lives entirely in [`Roster::build`]: every member holds the
//! doc's write capability, so anyone *in the doc* can append entries — but only
//! entries that pass the role rules affect membership. See the `removed member`
//! integration test in `tests/membership_docs.rs`.

use anyhow::{Context, Result};
use futures_lite::StreamExt;
use iroh_blobs::api::blobs::Blobs;
use iroh_docs::{api::Doc, store::Query, AuthorId};

use crate::roster::{Config, Entry, Roster};

/// Key prefix for roster entries inside the membership document.
const KEY_PREFIX: &[u8] = b"e/";

/// Publish a signed roster entry into the membership document. Keyed by the
/// entry's content id, so re-publishing the same entry is idempotent and
/// distinct entries coexist.
pub async fn publish_entry(doc: &Doc, author: AuthorId, entry: &Entry) -> Result<()> {
    let mut value = Vec::new();
    ciborium::into_writer(entry, &mut value).context("serialize entry")?;
    let mut key = KEY_PREFIX.to_vec();
    key.extend_from_slice(&entry.id());
    doc.set_bytes(author, key, value)
        .await
        .context("set_bytes")?;
    Ok(())
}

/// Read every roster entry currently in the document whose blob content is
/// available locally. Malformed entries and not-yet-synced blobs are skipped —
/// a hostile or partial writer can't break the read.
///
/// As a DoS safeguard (any member holds the doc write-cap and could append junk),
/// we only consider entries under our `e/` prefix, skip oversized values, and cap
/// how many we fold so a spammed replica can't peg CPU/memory. (Bounding the
/// *on-disk* growth a malicious member can cause needs originator compaction or a
/// rotate — see TODO.)
const MAX_ENTRIES: usize = 50_000;
const MAX_ENTRY_BYTES: u64 = 4096; // our entries are ~200B; anything large is junk

/// Result of reading the roster document: the entries whose content is locally
/// available, plus whether *every* candidate entry's content was readable. A
/// live sync inserts document entries before their blob content has downloaded,
/// so `complete == false` means the roster folded from `entries` is a partial
/// view and must not be treated as authoritative (it would look like members
/// vanished — closing their connections or even self-evicting this device).
pub struct LoadedEntries {
    pub entries: Vec<Entry>,
    pub complete: bool,
}

pub async fn load_entries_status(doc: &Doc, blobs: &Blobs) -> Result<LoadedEntries> {
    let mut out = Vec::new();
    let mut complete = true;
    let mut seen = 0usize;
    let mut stream = std::pin::pin!(doc.get_many(Query::all()).await?);
    while let Some(entry) = stream.next().await {
        let entry = entry?;
        if !entry.key().starts_with(KEY_PREFIX) || entry.content_len() > MAX_ENTRY_BYTES {
            continue;
        }
        seen += 1;
        if seen > MAX_ENTRIES {
            tracing::warn!("roster doc has >{MAX_ENTRIES} entries; truncating (possible spam)");
            break;
        }
        let Ok(bytes) = blobs.get_bytes(entry.content_hash()).await else {
            complete = false;
            continue; // blob not synced to this node yet
        };
        if let Ok(parsed) = ciborium::from_reader::<Entry, _>(bytes.as_ref()) {
            out.push(parsed);
        }
        // A malformed value from another writer is junk, not missing content:
        // it must not keep the roster marked incomplete forever.
    }
    Ok(LoadedEntries { entries: out, complete })
}

pub async fn load_entries(doc: &Doc, blobs: &Blobs) -> Result<Vec<Entry>> {
    Ok(load_entries_status(doc, blobs).await?.entries)
}

/// Fold the document into the current [`Roster`], also reporting whether the
/// underlying read was complete (see [`LoadedEntries`]).
pub async fn build_roster_with_peer(
    cfg: &Config,
    doc: &Doc,
    blobs: &Blobs,
    me: &crate::roster::Id,
) -> Result<(Roster, bool, bool)> {
    let loaded = load_entries_status(doc, blobs).await?;
    let (roster, removed_me) = Roster::build_tracked(cfg, &loaded.entries, me);
    Ok((roster, loaded.complete, removed_me))
}

/// Fold the document into the current [`Roster`], applying all role rules.
pub async fn build_roster(cfg: &Config, doc: &Doc, blobs: &Blobs) -> Result<Roster> {
    let loaded = load_entries_status(doc, blobs).await?;
    Ok(Roster::build(cfg, &loaded.entries))
}
