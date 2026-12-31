//! KaizerLive Sync transport: a tiny HTTP/1.1 client (std only, like `mcp_bridge`) so GUI Studio can talk to
//! the KaizerCore plugin's Live Sync server without WebView CORS / mixed-content limits. Signing (HMAC) and
//! everything else is done in `ui/js/guistudio/gs_live_sync.js`; this only carries the request.

use serde::Serialize;
use std::io::{Read, Write};
use std::net::{TcpStream, ToSocketAddrs};
use std::time::Duration;

const MAX_RESPONSE: usize = 16 * 1024 * 1024;

#[derive(Serialize)]
pub struct LiveResponse {
    pub status: u16,
    pub body: String,
}

/// `http://host[:port]` (scheme optional) -> (host, port)
fn parse_base(url: &str) -> Result<(String, u16), String> {
    let u = url.trim().trim_end_matches('/');
    if u.starts_with("https://") {
        return Err("https:// is not supported yet: use http:// (requests are signed), or an SSH tunnel".into());
    }
    let rest = u.strip_prefix("http://").unwrap_or(u);
    let host_port = rest.split('/').next().unwrap_or("");
    if host_port.is_empty() || host_port.chars().any(|c| c.is_whitespace() || c.is_control()) {
        return Err("Enter the server address, e.g. 127.0.0.1:28420".into());
    }
    let port_of = |p: &str| p.parse::<u16>().map_err(|_| format!("Bad port \"{}\"", p));
    if let Some(rest) = host_port.strip_prefix('[') {
        // [IPv6]:port
        let (h, after) = rest.split_once(']').ok_or("Bad address")?;
        let port = match after.strip_prefix(':') { Some(p) => port_of(p)?, None => 28420 };
        return Ok((h.to_string(), port));
    }
    match host_port.rsplit_once(':') {
        Some((h, p)) if !h.is_empty() => Ok((h.to_string(), port_of(p)?)),
        _ => Ok((host_port.to_string(), 28420)),
    }
}

fn validate_request_line(method: &str, path: &str) -> Result<(), String> {
    if method.is_empty()
        || !method.bytes().all(|b| b.is_ascii_alphabetic())
        || method.chars().any(|c| c == '\r' || c == '\n' || c.is_whitespace() || c.is_control())
    {
        return Err("Invalid HTTP method".into());
    }
    if !path.starts_with("/api/")
        || path.chars().any(|c| c == '\r' || c == '\n' || c.is_whitespace() || c.is_control())
    {
        return Err("Only valid /api/ requests are allowed".into());
    }
    Ok(())
}

fn request_blocking(url: &str, method: &str, path: &str, headers: &[(String, String)], body: &str) -> Result<LiveResponse, String> {
    let (host, port) = parse_base(url)?;
    validate_request_line(method, path)?;
    let addr = (host.as_str(), port)
        .to_socket_addrs()
        .map_err(|e| format!("Cannot find {}: {}", host, e))?
        .next()
        .ok_or_else(|| format!("Cannot find {}", host))?;
    let mut stream = TcpStream::connect_timeout(&addr, Duration::from_secs(5))
        .map_err(|e| format!("Cannot connect to {}:{} — is the server on and live-sync enabled? ({})", host, port, e))?;
    stream.set_read_timeout(Some(Duration::from_secs(20))).ok();
    stream.set_write_timeout(Some(Duration::from_secs(20))).ok();

    let mut req = format!(
        "{} {} HTTP/1.1\r\nHost: {}:{}\r\nUser-Agent: KaizerHUD-Studio\r\nAccept: application/json\r\nConnection: close\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: {}\r\n",
        method, path, host, port, body.len()
    );
    for (k, v) in headers {
        // header names / values are ours (X-KUI-*), but never let a newline through
        if k.contains(['\r', '\n', ':']) || v.contains(['\r', '\n']) {
            return Err("Bad header".into());
        }
        req.push_str(&format!("{}: {}\r\n", k, v));
    }
    req.push_str("\r\n");
    stream.write_all(req.as_bytes()).map_err(|e| e.to_string())?;
    stream.write_all(body.as_bytes()).map_err(|e| e.to_string())?;

    let mut raw = Vec::new();
    let mut buf = [0u8; 16384];
    loop {
        match stream.read(&mut buf) {
            Ok(0) => break,
            Ok(n) => {
                raw.extend_from_slice(&buf[..n]);
                if raw.len() > MAX_RESPONSE {
                    return Err("Response is too large".into());
                }
            }
            Err(e) if raw.is_empty() => return Err(format!("No answer from the server: {}", e)),
            Err(_) => break,
        }
    }
    parse_response(&raw)
}

fn parse_response(raw: &[u8]) -> Result<LiveResponse, String> {
    let split = raw.windows(4).position(|w| w == b"\r\n\r\n").ok_or("Not an HTTP answer")?;
    let head = String::from_utf8_lossy(&raw[..split]).to_string();
    let mut body = raw[split + 4..].to_vec();
    let mut lines = head.lines();
    let status: u16 = lines
        .next()
        .and_then(|l| l.split_whitespace().nth(1))
        .and_then(|s| s.parse().ok())
        .ok_or("Not an HTTP answer")?;
    let chunked = lines.any(|l| {
        let l = l.to_ascii_lowercase();
        l.starts_with("transfer-encoding:") && l.contains("chunked")
    });
    if chunked {
        body = dechunk(&body)?;
    }
    Ok(LiveResponse { status, body: String::from_utf8_lossy(&body).to_string() })
}

fn dechunk(data: &[u8]) -> Result<Vec<u8>, String> {
    let mut out = Vec::new();
    let mut i: usize = 0;
    loop {
        let rest = data.get(i..).ok_or("Bad chunked answer")?;
        let rel_end = rest
            .windows(2)
            .position(|w| w == b"\r\n")
            .ok_or("Bad chunked answer")?;
        let end = i.checked_add(rel_end).ok_or("Bad chunked answer")?;
        let size_slice = data.get(i..end).ok_or("Bad chunked answer")?;
        let size_txt = String::from_utf8_lossy(size_slice);
        let size = usize::from_str_radix(size_txt.split(';').next().unwrap_or("").trim(), 16)
            .map_err(|_| "Bad chunked answer")?;
        i = end.checked_add(2).ok_or("Bad chunked answer")?;
        if size == 0 {
            break;
        }
        let chunk_end = i.checked_add(size).ok_or("Bad chunked answer")?;
        let chunk = data.get(i..chunk_end).ok_or("Bad chunked answer")?;
        let next_i = chunk_end.checked_add(2).ok_or("Bad chunked answer")?;
        if data.get(chunk_end..next_i) != Some(b"\r\n".as_slice()) {
            return Err("Bad chunked answer".into());
        }
        out.extend_from_slice(chunk);
        i = next_i;
    }
    Ok(out)
}

/// One request to a KaizerCore Live Sync server: `url` = `http://host:port`, `path` = `/api/...`.
#[tauri::command]
pub async fn live_request(
    url: String,
    method: String,
    path: String,
    headers: Vec<(String, String)>,
    body: Option<String>,
) -> Result<LiveResponse, String> {
    let m = method.to_ascii_uppercase();
    if m != "GET" && m != "POST" {
        return Err("Only GET and POST".into());
    }
    let body = body.unwrap_or_default();
    tauri::async_runtime::spawn_blocking(move || request_blocking(&url, &m, &path, &headers, &body))
        .await
        .map_err(|e| e.to_string())?
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_addresses() {
        assert_eq!(parse_base("127.0.0.1:28420").unwrap(), ("127.0.0.1".into(), 28420));
        assert_eq!(parse_base("http://play.example.net:3000/").unwrap(), ("play.example.net".into(), 3000));
        assert_eq!(parse_base("myserver").unwrap(), ("myserver".into(), 28420));
        assert!(parse_base("https://x:1").is_err());
        assert!(parse_base("1.2.3.4:abc").is_err());
    }

    #[test]
    fn reads_plain_and_chunked_answers() {
        let r = parse_response(b"HTTP/1.1 200 OK\r\nContent-Length: 11\r\n\r\n{\"ok\":true}").unwrap();
        assert_eq!((r.status, r.body.as_str()), (200, "{\"ok\":true}"));
        let r = parse_response(b"HTTP/1.1 409 Conflict\r\nTransfer-Encoding: chunked\r\n\r\n4\r\n{\"a\"\r\n3\r\n:1}\r\n0\r\n\r\n").unwrap();
        assert_eq!((r.status, r.body.as_str()), (409, "{\"a\":1}"));
    }

    #[test]
    fn dechunk_rejects_overflow_and_truncated_input_without_panicking() {
        // Integer overflow in size (usize::MAX)
        assert!(dechunk(b"ffffffffffffffff\r\nabcd\r\n0\r\n\r\n").is_err());
        assert!(dechunk(b"ffffffff\r\nabcd\r\n0\r\n\r\n").is_err());
        // Truncated right after chunk payload (missing trailing CRLF, previously panicked on next data[i..])
        assert!(dechunk(b"4\r\nabcd").is_err());
        // Truncated with only \r after chunk payload
        assert!(dechunk(b"4\r\nabcd\r").is_err());
        // Wrong terminator after chunk payload
        assert!(dechunk(b"4\r\nabcdXX0\r\n\r\n").is_err());
        // Truncated mid-chunk
        assert!(dechunk(b"10\r\nabcd").is_err());
        // Missing final 0-chunk
        assert!(dechunk(b"4\r\nabcd\r\n").is_err());
        // Valid chunk with chunk extension
        assert_eq!(dechunk(b"4;ext=1\r\nping\r\n0\r\n\r\n").unwrap(), b"ping");
    }

    #[test]
    fn rejects_crlf_and_invalid_chars_in_request_line_and_host() {
        assert!(validate_request_line("GET", "/api/status").is_ok());
        assert!(validate_request_line("POST", "/api/push?pack=1").is_ok());
        assert!(validate_request_line("GET", "/api/x\r\nX-Injected: 1").is_err());
        assert!(validate_request_line("GET", "/api/x\nEvil").is_err());
        assert!(validate_request_line("GET", "/api/x HTTP/1.1").is_err());
        assert!(validate_request_line("GET", "/api/x\0y").is_err());
        assert!(validate_request_line("GET\r\n", "/api/x").is_err());
        assert!(validate_request_line("GET /", "/api/x").is_err());
        assert!(parse_base("127.0.0.1\r\nX-Evil: 1:28420").is_err());
    }
}
