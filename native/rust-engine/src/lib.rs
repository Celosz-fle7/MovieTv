use jni::objects::{JClass, JString};
use jni::sys::{jboolean, jint, jstring};
use jni::JNIEnv;
use std::collections::BTreeSet;
use std::sync::OnceLock;
use std::time::Duration;

static HTTP_CLIENT: OnceLock<reqwest::blocking::Client> = OnceLock::new();

fn shared_client() -> Result<&'static reqwest::blocking::Client, String> {
    if let Some(c) = HTTP_CLIENT.get() {
        return Ok(c);
    }
    let built = reqwest::blocking::Client::builder()
        .connect_timeout(Duration::from_secs(10))
        .timeout(Duration::from_secs(20))
        .pool_max_idle_per_host(8)
        .user_agent("NOBUZERO-STREAM/1.0")
        .build()
        .map_err(|e| e.to_string())?;
    let _ = HTTP_CLIENT.set(built);
    HTTP_CLIENT.get().ok_or_else(|| "HTTP client init failed".to_string())
}

fn is_url_allowed(url: &str, allow_emulator_http: bool) -> bool {
    url.starts_with("https://") || (allow_emulator_http && url.starts_with("http://10.0.2.2"))
}

fn escape_json(input: &str) -> String {
    input
        .replace('\\', "\\\\")
        .replace('"', "\\\"")
        .replace('\n', "\\n")
        .replace('\r', "\\r")
}

/// Parses a flat JSON object of string key-value headers without pulling heavy serde crates.
fn parse_flat_headers(raw: &str) -> Vec<(String, String)> {
    let trimmed = raw.trim();
    if trimmed.is_empty() || trimmed == "{}" {
        return Vec::new();
    }
    let mut result = Vec::new();
    let bytes = trimmed.as_bytes();
    let mut i = 0;
    while i < bytes.len() {
        while i < bytes.len() && bytes[i] != b'"' {
            i += 1;
        }
        if i >= bytes.len() {
            break;
        }
        let (key, next_i) = read_json_string(trimmed, i);
        i = next_i;
        while i < bytes.len() && bytes[i] != b':' {
            i += 1;
        }
        if i >= bytes.len() {
            break;
        }
        i += 1;
        while i < bytes.len() && bytes[i] != b'"' {
            i += 1;
        }
        if i >= bytes.len() {
            break;
        }
        let (val, next_j) = read_json_string(trimmed, i);
        i = next_j;
        if !key.is_empty() {
            result.push((key, val));
        }
    }
    result
}

fn read_json_string(s: &str, start_quote: usize) -> (String, usize) {
    let mut out = String::new();
    let mut chars = s[start_quote + 1..].char_indices();
    let mut escaped = false;
    while let Some((idx, ch)) = chars.next() {
        if escaped {
            out.push(ch);
            escaped = false;
        } else if ch == '\\' {
            escaped = true;
        } else if ch == '"' {
            return (out, start_quote + 1 + idx + 1);
        } else {
            out.push(ch);
        }
    }
    (out, s.len())
}

fn normalize_video_codec(raw: &str) -> Option<&'static str> {
    let lower = raw.trim().to_ascii_lowercase();
    if lower.starts_with("avc1") || lower.starts_with("avc3") || lower == "h264" || lower.contains("video/avc") {
        Some("avc1")
    } else if lower.starts_with("vp09") || lower.starts_with("vp9") || lower.contains("on2.vp9") {
        Some("vp9")
    } else if lower.starts_with("av01") || lower == "av1" || lower.contains("video/av01") {
        Some("av01")
    } else if lower.starts_with("hvc1") || lower.starts_with("hev1") || lower == "hevc" || lower == "h265" || lower.contains("video/hevc") {
        Some("hevc")
    } else {
        None
    }
}

fn normalize_audio_codec(raw: &str) -> Option<&'static str> {
    let lower = raw.trim().to_ascii_lowercase();
    if lower.starts_with("mp4a") || lower == "aac" {
        Some("aac")
    } else if lower.starts_with("opus") {
        Some("opus")
    } else if lower.starts_with("ec-3") || lower.starts_with("ac-3") || lower == "eac3" || lower == "ac3" {
        Some("dolby")
    } else if lower.starts_with("vorbis") {
        Some("vorbis")
    } else {
        None
    }
}

fn detect_stream_format(url: &str, content_type: &str, body: &str) -> &'static str {
    let u = url.to_ascii_lowercase();
    let ct = content_type.to_ascii_lowercase();
    let trimmed = body.trim_start();
    if trimmed.starts_with("#EXTM3U") || u.contains(".m3u8") || ct.contains("mpegurl") {
        "HLS"
    } else if trimmed.contains("<MPD") || trimmed.contains("<mpd") || u.contains(".mpd") || ct.contains("dash+xml") {
        "DASH"
    } else if u.contains(".mp4") || u.contains(".m4s") || ct.contains("video/mp4") || body.contains("ftyp") {
        "MP4"
    } else if u.contains(".webm") || ct.contains("video/webm") {
        "WEBM"
    } else if u.contains(".mkv") || ct.contains("matroska") {
        "MKV"
    } else {
        "ANY"
    }
}

fn extract_codecs_from_manifest(body: &str) -> Vec<String> {
    let mut raw_codecs = Vec::new();
    for line in body.lines() {
        let lower = line.to_ascii_lowercase();
        let mut search_from = 0usize;
        while let Some(pos) = lower[search_from..].find("codecs=\"") {
            let abs_start = search_from + pos + 8;
            if let Some(end_rel) = line[abs_start..].find('"') {
                let slice = &line[abs_start..abs_start + end_rel];
                for part in slice.split(',') {
                    let trimmed = part.trim();
                    if !trimmed.is_empty() && !raw_codecs.iter().any(|c| c == trimmed) {
                        raw_codecs.push(trimmed.to_string());
                    }
                }
                search_from = abs_start + end_rel + 1;
            } else {
                break;
            }
        }
    }
    raw_codecs
}

pub fn inspect_stream_metadata(url: &str, content_type: &str, body: &str) -> String {
    let format = detect_stream_format(url, content_type, body);
    let raw_codecs = extract_codecs_from_manifest(body);
    let mut video_set: BTreeSet<&'static str> = BTreeSet::new();
    let mut audio_set: BTreeSet<&'static str> = BTreeSet::new();

    for c in &raw_codecs {
        if let Some(v) = normalize_video_codec(c) {
            video_set.insert(v);
        }
        if let Some(a) = normalize_audio_codec(c) {
            audio_set.insert(a);
        }
    }

    // Check URL or container/MIME hints for progressive MP4/WebM/ANY streams
    let combined_hints = format!("{} {}", url.to_ascii_lowercase(), content_type.to_ascii_lowercase());
    for (needle, codec) in [
        ("av01", "av01"),
        ("av1", "av01"),
        ("vp09", "vp9"),
        ("vp9", "vp9"),
        ("avc1", "avc1"),
        ("h264", "avc1"),
        ("hevc", "hevc"),
        ("hvc1", "hevc"),
        ("hev1", "hevc"),
    ] {
        if combined_hints.contains(needle) {
            video_set.insert(codec);
        }
    }

    if video_set.is_empty() {
        video_set.insert("any");
    }

    let video_json = video_set
        .iter()
        .map(|c| format!("\"{}\"", c))
        .collect::<Vec<_>>()
        .join(",");
    let audio_json = audio_set
        .iter()
        .map(|c| format!("\"{}\"", c))
        .collect::<Vec<_>>()
        .join(",");
    let raw_json = raw_codecs
        .iter()
        .map(|c| format!("\"{}\"", escape_json(c)))
        .collect::<Vec<_>>()
        .join(",");
    let has_resolution = body.contains("RESOLUTION=") || body.contains("width=") || body.contains("height=");
    let supports_adaptive = format == "HLS" || format == "DASH";

    format!(
        "{{\"streamFormat\":\"{}\",\"manifestType\":\"{}\",\"videoCodecs\":[{}],\"audioCodecs\":[{}],\"codecs\":[{}],\"hasResolutionMetadata\":{},\"supportsAdaptive\":{}}}",
        format, format, video_json, audio_json, raw_json, has_resolution, supports_adaptive
    )
}

#[no_mangle]
pub extern "system" fn Java_com_nobuzero_stream_nativebridge_NativeHttpClient_nativeRequest(
    mut env: JNIEnv,
    _class: JClass,
    method: JString,
    url: JString,
    headers_json: JString,
    body: JString,
    timeout_ms: jint,
    allow_emulator_http: jboolean,
) -> jstring {
    let result = (|| -> Result<String, String> {
        let method_str: String = env.get_string(&method).map_err(|e| e.to_string())?.into();
        let url_str: String = env.get_string(&url).map_err(|e| e.to_string())?.into();
        let headers_raw: String = env.get_string(&headers_json).map_err(|e| e.to_string())?.into();
        let body_str: String = env.get_string(&body).map_err(|e| e.to_string())?.into();
        let allow_emu = allow_emulator_http != 0;

        if !is_url_allowed(&url_str, allow_emu) {
            return Err("Only HTTPS URLs are allowed".into());
        }

        let client = shared_client()?;
        let parsed_method = reqwest::Method::from_bytes(method_str.trim().to_ascii_uppercase().as_bytes())
            .map_err(|e| format!("Invalid HTTP method: {}", e))?;

        let mut req = client.request(parsed_method, &url_str);
        if timeout_ms > 0 {
            req = req.timeout(Duration::from_millis(timeout_ms as u64));
        }
        for (k, v) in parse_flat_headers(&headers_raw) {
            req = req.header(k, v);
        }
        if !body_str.is_empty() {
            req = req.body(body_str);
        }

        let response = req.send().map_err(|e| e.to_string())?;
        let status = response.status().as_u16();
        let text = response.text().map_err(|e| e.to_string())?;
        if !(200..300).contains(&status) {
            return Err(format!("HTTP_STATUS:{}:{}", status, text));
        }
        Ok(text)
    })();

    match result {
        Ok(body) => env.new_string(body).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut()),
        Err(error) => {
            let _ = env.throw_new("java/io/IOException", error);
            std::ptr::null_mut()
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_nobuzero_stream_nativebridge_NativeHttpClient_nativeGet(
    mut env: JNIEnv,
    _class: JClass,
    url: JString,
    bearer_token: JString,
) -> jstring {
    let result = (|| -> Result<String, String> {
        let url_str: String = env.get_string(&url).map_err(|e| e.to_string())?.into();
        let token: String = env.get_string(&bearer_token).map_err(|e| e.to_string())?.into();

        if !is_url_allowed(&url_str, false) {
            return Err("Only HTTPS URLs are allowed".into());
        }

        let client = shared_client()?;
        let mut request = client.get(&url_str);
        if !token.is_empty() {
            request = request.bearer_auth(token);
        }
        let response = request.send().map_err(|e| e.to_string())?;
        let status = response.status().as_u16();
        let body = response.text().map_err(|e| e.to_string())?;
        if !(200..300).contains(&status) {
            return Err(format!("HTTP_STATUS:{}:{}", status, body));
        }
        Ok(body)
    })();

    match result {
        Ok(body) => env.new_string(body).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut()),
        Err(error) => {
            let _ = env.throw_new("java/io/IOException", error);
            std::ptr::null_mut()
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_nobuzero_stream_nativebridge_NativeStreamInspector_nativeInspectStream(
    mut env: JNIEnv,
    _class: JClass,
    url: JString,
    content_type: JString,
    content: JString,
) -> jstring {
    let result = (|| -> Result<String, String> {
        let url_str: String = env.get_string(&url).map_err(|e| e.to_string())?.into();
        let ct_str: String = env.get_string(&content_type).map_err(|e| e.to_string())?.into();
        let content_str: String = env.get_string(&content).map_err(|e| e.to_string())?.into();
        Ok(inspect_stream_metadata(&url_str, &ct_str, &content_str))
    })();

    match result {
        Ok(json) => env.new_string(json).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut()),
        Err(error) => {
            let _ = env.throw_new("java/lang/IllegalArgumentException", error);
            std::ptr::null_mut()
        }
    }
}

#[no_mangle]
pub extern "system" fn Java_com_nobuzero_stream_nativebridge_NativeStreamInspector_nativeInspectManifest(
    mut env: JNIEnv,
    _class: JClass,
    content: JString,
) -> jstring {
    let result = (|| -> Result<String, String> {
        let content_str: String = env.get_string(&content).map_err(|e| e.to_string())?.into();
        Ok(inspect_stream_metadata("", "", &content_str))
    })();
    match result {
        Ok(json) => env.new_string(json).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut()),
        Err(error) => {
            let _ = env.throw_new("java/lang/IllegalArgumentException", error);
            std::ptr::null_mut()
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn detects_dash_av01_vp9_avc1_lowercase_codecs() {
        let mpd = r#"<MPD><Period><AdaptationSet mimeType="video/mp4"><Representation codecs="av01.0.08M.08" width="1920"/><Representation codecs="vp09.00.41.08" width="1920"/><Representation codecs="avc1.640028" width="1280"/></AdaptationSet></Period></MPD>"#;
        let out = inspect_stream_metadata("https://cdn.example.com/master.mpd", "application/dash+xml", mpd);
        assert!(out.contains("\"streamFormat\":\"DASH\""));
        assert!(out.contains("\"av01\""));
        assert!(out.contains("\"vp9\""));
        assert!(out.contains("\"avc1\""));
        assert!(out.contains("\"hasResolutionMetadata\":true"));
    }

    #[test]
    fn detects_hls_and_mp4_and_any() {
        let hls = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=4000000,RESOLUTION=1920x1080,CODECS=\"avc1.640028,mp4a.40.2\"\n1080p.m3u8";
        let out_hls = inspect_stream_metadata("https://cdn.example.com/live.m3u8", "", hls);
        assert!(out_hls.contains("\"streamFormat\":\"HLS\""));
        assert!(out_hls.contains("\"avc1\""));
        assert!(out_hls.contains("\"aac\""));

        let out_mp4 = inspect_stream_metadata("https://cdn.example.com/movie_av01.mp4", "video/mp4", "");
        assert!(out_mp4.contains("\"streamFormat\":\"MP4\""));
        assert!(out_mp4.contains("\"av01\""));

        let out_any = inspect_stream_metadata("https://cdn.example.com/stream/play?id=123", "", "");
        assert!(out_any.contains("\"streamFormat\":\"ANY\""));
        assert!(out_any.contains("\"any\""));
    }
}
