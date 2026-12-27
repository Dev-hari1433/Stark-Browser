//! Fetches one file over several connections at once.
//!
//! Many servers give each connection only so much, and far away ones take long to get up to
//! speed. So the file is cut into pieces: whoever has nothing left to do takes over half of
//! what another connection still has before it, until everything is there.
//!
//! The part file has its full size from the beginning then, with holes. What is missing stands
//! in a map next to it, which is gone once the file is whole.

use std::fs::{self, File, OpenOptions};
use std::io;
use std::os::unix::fs::FileExt;
use std::path::{Path, PathBuf};
use std::sync::{Mutex, MutexGuard, PoisonError};
use std::time::{Duration, Instant};

use futures_util::StreamExt;
use futures_util::stream::FuturesUnordered;
use http::header::{CONTENT_RANGE, HeaderName, IF_RANGE, RANGE};
use http::{HeaderValue, Response};
use http_body_util::BodyExt;
use hyper::body::Incoming;
use serde::{Deserialize, Serialize};
use url::Url;

use crate::client::HttpClient;
use crate::download::{
    ContentRange, DownloadError, Event, HEAD_TIMEOUT, PROGRESS_INTERVAL, STALL_TIMEOUT,
};

/// Below this, opening more connections takes longer than it saves.
pub(crate) const WORTH_IT: u64 = 8 * 1024 * 1024;
const CONNECTIONS: usize = 4;
const SMALLEST: u64 = 1024 * 1024;
/// How much a crash can cost.
const SAVE_INTERVAL: Duration = Duration::from_secs(1);

/// What is still missing of a part file with holes.
#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
pub(crate) struct Map {
    pub total: u64,
    /// From the first byte of each hole to the one after its last, in order.
    pub missing: Vec<(u64, u64)>,
}

impl Map {
    /// `None` if the part file is a plain beginning of the file.
    pub fn load(part: &Path) -> io::Result<Option<Self>> {
        let text = match fs::read(map_path(part)) {
            Ok(text) => text,
            Err(error) if error.kind() == io::ErrorKind::NotFound => return Ok(None),
            Err(error) => return Err(error),
        };
        let size = match fs::metadata(part) {
            Ok(file) => file.len(),
            Err(error) if error.kind() == io::ErrorKind::NotFound => return Ok(None),
            Err(error) => return Err(error),
        };
        Ok(match serde_json::from_slice::<Self>(&text) {
            Ok(map) if map.is_sound() => (map.total == size).then_some(map),
            // The file has holes, but nobody knows where.
            _ => Some(Self { total: size, missing: vec![(0, size)] }),
        })
    }

    fn is_sound(&self) -> bool {
        let mut last = 0;
        self.missing.iter().all(|&(start, end)| {
            let fits = last <= start && start < end && end <= self.total;
            last = end;
            fits
        })
    }

    pub fn received(&self) -> u64 {
        self.total - self.missing.iter().map(|(start, end)| end - start).sum::<u64>()
    }

    /// Never leaves half a map behind.
    fn save(&self, part: &Path) -> io::Result<()> {
        let path = map_path(part);
        let mut new = path.clone().into_os_string();
        new.push(".new");
        fs::write(&new, serde_json::to_vec(self).map_err(io::Error::other)?)?;
        fs::rename(new, path)
    }

    pub fn delete(part: &Path) -> io::Result<()> {
        match fs::remove_file(map_path(part)) {
            Err(error) if error.kind() != io::ErrorKind::NotFound => Err(error),
            _ => Ok(()),
        }
    }
}

pub(crate) fn map_path(part: &Path) -> PathBuf {
    let mut path = part.as_os_str().to_owned();
    path.push(".map");
    path.into()
}

/// How to ask for a piece.
pub(crate) struct Source<'a> {
    pub client: &'a HttpClient,
    /// Where the redirects led to.
    pub url: Url,
    pub headers: Vec<(HeaderName, HeaderValue)>,
    /// Makes sure that all pieces are of the same file.
    pub condition: HeaderValue,
}

struct Piece {
    at: u64,
    end: u64,
    /// Whether a connection takes care of it.
    taken: bool,
}

struct Pieces<'a> {
    part: &'a Path,
    file: File,
    total: u64,
    received: u64,
    list: Vec<Piece>,
}

impl Pieces<'_> {
    /// Something to do for a connection: what nobody cares for, or half of the largest rest.
    fn take(&mut self) -> Option<usize> {
        if let Some(index) = self.list.iter().position(|it| !it.taken && it.at < it.end) {
            self.list[index].taken = true;
            return Some(index);
        }
        let largest = self.list.iter_mut().max_by_key(|it| it.end - it.at)?;
        let rest = largest.end - largest.at;
        if rest < 2 * SMALLEST {
            return None;
        }
        let (middle, end) = (largest.at + rest / 2, largest.end);
        largest.end = middle;
        self.list.push(Piece { at: middle, end, taken: true });
        Some(self.list.len() - 1)
    }

    /// Nobody does this any more. The connection before it may simply go on into it, which is all
    /// there is when a server does not want several of them.
    fn give_back(&mut self, index: usize) {
        self.list[index].taken = false;
        let (at, end) = (self.list[index].at, self.list[index].end);
        if at == end {
            return;
        }
        if let Some(before) = self.list.iter_mut().find(|it| it.taken && it.end == at) {
            before.end = end;
            self.list[index].at = end;
        }
    }

    /// Returns whether the piece needs more. Its end may have come closer since it was asked for.
    fn write(&mut self, index: usize, data: &[u8]) -> io::Result<bool> {
        let piece = &mut self.list[index];
        let room = usize::try_from(piece.end - piece.at).unwrap_or(usize::MAX);
        let data = &data[..data.len().min(room)];
        self.file.write_all_at(data, piece.at)?;
        piece.at += data.len() as u64;
        self.received += data.len() as u64;
        Ok(piece.at < piece.end)
    }

    fn map(&self) -> Map {
        let mut missing: Vec<_> =
            self.list.iter().filter(|it| it.at < it.end).map(|it| (it.at, it.end)).collect();
        missing.sort_unstable();
        Map { total: self.total, missing }
    }
}

/// However the download ends, what has arrived counts the next time.
impl Drop for Pieces<'_> {
    fn drop(&mut self) {
        let saved = if self.received == self.total {
            Map::delete(self.part)
        } else {
            self.map().save(self.part)
        };
        if let Err(error) = saved {
            tracing::warn!(%error, "could not note what is missing of a download");
        }
    }
}

fn lock<'a, 'b>(pieces: &'a Mutex<Pieces<'b>>) -> MutexGuard<'a, Pieces<'b>> {
    pieces.lock().unwrap_or_else(PoisonError::into_inner)
}

/// Completes the part file. `first` is the answer that begins with the first hole.
///
/// Everything happens within this future, so dropping it ends all connections.
pub(crate) async fn receive(
    source: &Source<'_>,
    first: Response<Incoming>,
    part: &Path,
    map: Map,
    on_event: &mut (impl FnMut(Event) + Send),
) -> Result<u64, DownloadError> {
    let file = OpenOptions::new().write(true).open(part)?;
    // In this order: a file of the full size without a map would pass for a whole one.
    map.save(part)?;
    file.set_len(map.total)?;
    let (total, mut reported) = (map.total, map.received());
    let mut list: Vec<_> =
        map.missing.iter().map(|&(at, end)| Piece { at, end, taken: false }).collect();
    list[0].taken = true;
    let pieces = Mutex::new(Pieces { part, file, total, received: reported, list });

    let mut workers = FuturesUnordered::new();
    // Before the one that has its answer already, which would leave them less to do.
    for _ in 1..CONNECTIONS {
        // With HTTP/2, all requests of one client would share a single connection.
        workers.push(work(source, source.client.separate(), &pieces, None));
    }
    workers.push(work(source, source.client.clone(), &pieces, Some(first)));
    let mut failure = None;
    let mut saved = Instant::now();
    let mut tick = tokio::time::interval(PROGRESS_INTERVAL);
    loop {
        tokio::select! {
            done = workers.next() => match done {
                None => break,
                Some(Ok(())) => {}
                Some(Err(error @ (DownloadError::Disk(_) | DownloadError::DiskFull))) => return Err(error),
                // The others go on without it.
                Some(Err(error)) => failure = Some(error),
            },
            _ = tick.tick() => {
                let received = lock(&pieces).received;
                if received != reported {
                    reported = received;
                    on_event(Event::Progress { received });
                }
                if saved.elapsed() >= SAVE_INTERVAL {
                    saved = Instant::now();
                    let map = lock(&pieces).map();
                    map.save(part)?;
                }
            }
        }
    }
    let received = lock(&pieces).received;
    if received != reported {
        on_event(Event::Progress { received });
    }
    if received == total {
        return Ok(total);
    }
    let reason = failure.map_or_else(|| "something is missing".to_owned(), |it| it.to_string());
    Err(DownloadError::Interrupted(reason))
}

/// One connection. It ends once there is nothing left for it, or when the server refuses it.
async fn work(
    source: &Source<'_>,
    client: HttpClient,
    pieces: &Mutex<Pieces<'_>>,
    mut answer: Option<Response<Incoming>>,
) -> Result<(), DownloadError> {
    loop {
        let index = if answer.is_some() { Some(0) } else { lock(pieces).take() };
        let Some(index) = index else { return Ok(()) };
        let begin = lock(pieces).list[index].at;
        let result = fetch_piece(source, &client, pieces, index, answer.take()).await;
        let at = lock(pieces).list[index].at;
        lock(pieces).give_back(index);
        match result {
            // A connection that was good for something may just be lost.
            Err(DownloadError::Interrupted(_)) if at > begin => {}
            result => result?,
        }
    }
}

async fn fetch_piece(
    source: &Source<'_>,
    client: &HttpClient,
    pieces: &Mutex<Pieces<'_>>,
    index: usize,
    answer: Option<Response<Incoming>>,
) -> Result<(), DownloadError> {
    let response = match answer {
        Some(answer) => answer,
        None => ask(source, client, pieces, index).await?,
    };
    let mut body = response.into_body();
    loop {
        let frame = tokio::time::timeout(STALL_TIMEOUT, body.frame())
            .await
            .map_err(|_| DownloadError::Interrupted("the server stopped sending".into()))?;
        let data = match frame {
            None => return Err(DownloadError::Interrupted("the server stopped early".into())),
            Some(Err(error)) => return Err(DownloadError::Interrupted(error.to_string())),
            Some(Ok(frame)) => frame.into_data().unwrap_or_default(),
        };
        if !lock(pieces).write(index, &data)? {
            return Ok(());
        }
        // A connection that always has something would keep the others and the progress waiting.
        tokio::task::coop::consume_budget().await;
    }
}

async fn ask(
    source: &Source<'_>,
    client: &HttpClient,
    pieces: &Mutex<Pieces<'_>>,
    index: usize,
) -> Result<Response<Incoming>, DownloadError> {
    let (start, end, total) = {
        let pieces = lock(pieces);
        (pieces.list[index].at, pieces.list[index].end, pieces.total)
    };
    let range = HeaderValue::from_str(&format!("bytes={start}-{}", end - 1))
        .map_err(|error| DownloadError::Disk(io::Error::other(error)))?;
    let mut headers = source.headers.clone();
    headers.extend([(RANGE, range), (IF_RANGE, source.condition.clone())]);
    let response = tokio::time::timeout(HEAD_TIMEOUT, client.get(&source.url, headers))
        .await
        .map_err(|_| DownloadError::Connection("the server took too long to answer".into()))??;
    let range = response.headers().get(CONTENT_RANGE).and_then(|value| value.to_str().ok());
    match range.and_then(ContentRange::parse) {
        Some(ContentRange::Part { start: first, total: size, .. })
            if response.status() == 206
                && first == start
                && size.is_none_or(|size| size == total) =>
        {
            Ok(response)
        }
        _ => Err(DownloadError::Status(response.status())),
    }
}

#[cfg(test)]
mod tests {
    use std::sync::Arc;
    use std::sync::atomic::{AtomicUsize, Ordering};

    use bytes::Bytes;
    use http::{Request, StatusCode};
    use http_body_util::Full;

    use super::*;
    use crate::download::{self, Transfer, Validator, fetch};
    use crate::testing::{Answer, client, http_server};

    const SIZE: usize = 12 * 1024 * 1024 + 123;

    fn content() -> Bytes {
        (0..SIZE).map(|it| (it * 31 + it / 1000) as u8).collect::<Vec<_>>().into()
    }

    /// What a request asks for, with an exclusive end.
    fn range_of(request: &Request<Incoming>) -> Option<(usize, usize)> {
        let range = request.headers().get(RANGE)?.to_str().unwrap().strip_prefix("bytes=").unwrap();
        let (start, last) = range.split_once('-').unwrap();
        Some((start.parse().unwrap(), last.parse().map_or(SIZE, |last: usize| last + 1)))
    }

    fn answer(content: &Bytes, range: Option<(usize, usize)>, tag: &str) -> Answer {
        let (start, end) = range.unwrap_or((0, SIZE));
        let builder = Response::builder()
            .header("ETag", tag)
            .header("Accept-Ranges", "bytes")
            .status(if range.is_some() { StatusCode::PARTIAL_CONTENT } else { StatusCode::OK });
        let builder = match range {
            Some(_) => builder.header(CONTENT_RANGE, format!("bytes {start}-{}/{SIZE}", end - 1)),
            None => builder,
        };
        builder.body(Full::new(content.slice(start..end))).unwrap()
    }

    struct Setup {
        folder: tempfile::TempDir,
        transfer: Transfer,
    }

    impl Setup {
        fn new(url: Url) -> Self {
            let folder = tempfile::tempdir().unwrap();
            let part = folder.path().join("7");
            let transfer =
                Transfer { url, headers: Vec::new(), part, validator: None, proven: false };
            Self { folder, transfer }
        }

        async fn expect(&self, content: &Bytes) {
            let (client, mut last) = (client(), 0);
            let size = fetch(&client, &self.transfer, |event| {
                if let Event::Progress { received } = event {
                    assert!(received >= last, "it never goes back");
                    last = received;
                }
            });
            assert_eq!(size.await.unwrap(), SIZE as u64);
            assert_eq!(last, SIZE as u64);
            assert!(fs::read(&self.transfer.part).unwrap() == *content);
            let files = fs::read_dir(self.folder.path()).unwrap().count();
            assert_eq!(files, 1, "nothing stays next to the file");
        }
    }

    #[tokio::test(flavor = "multi_thread")]
    async fn a_large_file_comes_in_pieces() {
        let content = content();
        let (body, asked) = (content.clone(), Arc::new(Mutex::new(Vec::new())));
        let log = asked.clone();
        let url = http_server(move |request| {
            let range = range_of(&request);
            log.lock().unwrap().push(range);
            let answer = answer(&body, range, "\"a\"");
            async move { answer }
        })
        .await;
        Setup::new(url).expect(&content).await;
        let asked = asked.lock().unwrap();
        assert_eq!(asked[0], None);
        assert!(asked.len() >= CONNECTIONS, "{asked:?}");
        assert!(asked[1..].iter().all(Option::is_some));
    }

    #[tokio::test]
    async fn a_server_that_allows_one_connection_is_enough() {
        let content = content();
        for status in [StatusCode::SERVICE_UNAVAILABLE, StatusCode::OK] {
            let (body, count) = (content.clone(), Arc::new(AtomicUsize::new(0)));
            let url = http_server(move |request| {
                let isolated = count.fetch_add(1, Ordering::Relaxed) == 0;
                let mut answer = answer(&body, None, if isolated { "\"a\"" } else { "\"b\"" });
                // Or the file is another one by now.
                *answer.status_mut() = if isolated { StatusCode::OK } else { status };
                assert_eq!(isolated, range_of(&request).is_none());
                async move { answer }
            })
            .await;
            Setup::new(url).expect(&content).await;
        }
    }

    #[tokio::test]
    async fn what_has_arrived_is_not_asked_for_again() {
        let content = content();
        let (body, asked) = (content.clone(), Arc::new(Mutex::new(Vec::new())));
        let log = asked.clone();
        let url = http_server(move |request| {
            let range = range_of(&request);
            log.lock().unwrap().push(range);
            let answer = answer(&body, range, "\"a\"");
            async move { answer }
        })
        .await;
        let mut setup = Setup::new(url);
        let (first, second) = ((1000, 2000), (5_000_000, 6_000_000));
        let mut part = content.to_vec();
        part[1000..2000].fill(0);
        part[5_000_000..6_000_000].fill(0);
        fs::write(&setup.transfer.part, part).unwrap();
        let map = Map { total: SIZE as u64, missing: vec![first, second] };
        map.save(&setup.transfer.part).unwrap();
        assert_eq!(download::stored(&setup.transfer.part).unwrap(), SIZE as u64 - 1_001_000);
        setup.transfer.validator = Some(Validator::ETag("\"a\"".into()));
        setup.expect(&content).await;
        let mut asked = asked.lock().unwrap().clone();
        asked.sort_unstable();
        assert_eq!(asked, [Some((1000, SIZE)), Some((5_000_000, 6_000_000))]);

        // Without a way to tell whether it is the same file, all of it is asked for.
        fs::write(&setup.transfer.part, vec![0; SIZE]).unwrap();
        map.save(&setup.transfer.part).unwrap();
        setup.transfer.validator = None;
        setup.expect(&content).await;
    }

    #[tokio::test]
    async fn another_file_starts_over() {
        let content = content();
        let body = content.clone();
        let url = http_server(move |request| {
            let same = request.headers().get(IF_RANGE).is_some_and(|it| it == "\"new\"");
            let range = range_of(&request).filter(|_| same);
            let answer = answer(&body, range, "\"new\"");
            async move { answer }
        })
        .await;
        let mut setup = Setup::new(url);
        fs::write(&setup.transfer.part, vec![0; SIZE]).unwrap();
        let map = Map { total: SIZE as u64, missing: vec![(0, 10)] };
        map.save(&setup.transfer.part).unwrap();
        setup.transfer.validator = Some(Validator::ETag("\"old\"".into()));
        let mut started = Vec::new();
        fetch(&client(), &setup.transfer, |event| {
            if let Event::Started(it) = event {
                started.push(it.resumed_at);
            }
        })
        .await
        .unwrap();
        assert_eq!(started, [0]);
        assert!(fs::read(&setup.transfer.part).unwrap() == content);
    }

    /// A server that answers but never sends the rest of what comes after `limit` bytes.
    #[tokio::test]
    async fn stopping_keeps_every_piece() {
        use tokio::io::{AsyncReadExt, AsyncWriteExt};
        let listener = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let url: Url = format!("http://{}/", listener.local_addr().unwrap()).parse().unwrap();
        let content = content();
        let body = content.clone();
        tokio::spawn(async move {
            while let Ok((mut stream, _)) = listener.accept().await {
                let body = body.clone();
                tokio::spawn(async move {
                    let mut request = Vec::new();
                    while !request.ends_with(b"\r\n\r\n") {
                        request.push(stream.read_u8().await.unwrap());
                    }
                    let request = String::from_utf8(request).unwrap().to_ascii_lowercase();
                    let range = request.split("\r\nrange: bytes=").nth(1).map(|it| {
                        let (start, last) = it.lines().next().unwrap().split_once('-').unwrap();
                        (start.parse::<usize>().unwrap(), last.parse().unwrap_or(SIZE - 1))
                    });
                    let (start, last) = range.unwrap_or((0, SIZE - 1));
                    let status = if range.is_some() { 206 } else { 200 };
                    let head = format!(
                        "HTTP/1.1 {status} X\r\nETag: \"a\"\r\nAccept-Ranges: bytes\r\n\
                         Content-Range: bytes {start}-{last}/{SIZE}\r\nContent-Length: {}\r\n\r\n",
                        last + 1 - start
                    );
                    stream.write_all(head.as_bytes()).await.unwrap();
                    stream.write_all(&body[start..start + 100_000]).await.unwrap();
                    std::future::pending::<()>().await;
                });
            }
        });
        let setup = Setup::new(url);
        let part = &setup.transfer.part;
        let mut received = 0;
        {
            let (sender, mut progress) = tokio::sync::mpsc::unbounded_channel();
            let client = client();
            let task = fetch(&client, &setup.transfer, move |event| {
                if let Event::Progress { received } = event {
                    sender.send(received).unwrap();
                }
            });
            tokio::pin!(task);
            while received < CONNECTIONS as u64 * 100_000 {
                tokio::select! {
                    _ = &mut task => panic!("the server never finishes"),
                    Some(now) = progress.recv() => received = now,
                }
            }
        }
        assert_eq!(download::stored(part).unwrap(), received);
        let map = Map::load(part).unwrap().unwrap();
        assert_eq!(map.missing.len(), CONNECTIONS);
        let file = fs::read(part).unwrap();
        let mut at = 0;
        for (start, end) in map.missing.into_iter().chain([(SIZE as u64, 0)]) {
            assert!(file[at..start as usize] == content[at..start as usize]);
            at = end as usize;
        }
        download::delete(part).unwrap();
        assert_eq!(fs::read_dir(setup.folder.path()).unwrap().count(), 0);
    }

    #[test]
    fn only_a_map_that_fits_counts() {
        let folder = tempfile::tempdir().unwrap();
        let part = folder.path().join("1");
        fs::write(&part, [1; 100]).unwrap();
        assert_eq!(download::stored(&part).unwrap(), 100);
        let map = Map { total: 100, missing: vec![(10, 20), (30, 90)] };
        map.save(&part).unwrap();
        assert_eq!(download::stored(&part).unwrap(), 30);
        // It was written, but the file did not get its size any more.
        fs::write(&part, [1; 50]).unwrap();
        assert_eq!(download::stored(&part).unwrap(), 50);
        for broken in
            ["", "{", r#"{"total":50,"missing":[[20,10]]}"#, r#"{"total":50,"missing":[[0,60]]}"#]
        {
            fs::write(map_path(&part), broken).unwrap();
            assert_eq!(download::stored(&part).unwrap(), 0, "{broken}");
        }
    }
}
