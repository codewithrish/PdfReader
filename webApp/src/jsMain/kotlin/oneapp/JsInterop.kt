package oneapp

internal val makeUint8Array: (dynamic) -> dynamic =
    js("function(b) { return new Uint8Array(b); }")

internal val makeUint8ArraySized: (Int) -> dynamic =
    js("function(n) { return new Uint8Array(n); }")

internal val makeBlob: (dynamic, String) -> dynamic =
    js("function(parts, type) { return new Blob(parts, { type: type }); }")

internal val makeBlobPlain: (dynamic) -> dynamic =
    js("function(parts) { return new Blob(parts); }")

internal val makeObjectKeys: (dynamic) -> Array<String> =
    js("function(o) { return Object.keys(o); }")

internal val decodeUriPath: (String) -> String =
    js("function(s) { return decodeURIComponent(s.split('#')[0]); }")

internal val parseXmlString: (String) -> dynamic =
    js("function(s) { return new DOMParser().parseFromString(s, 'application/xml'); }")

internal val decodeUtf8Fatal: (dynamic) -> String =
    js("function(b) { return new TextDecoder('utf-8', { fatal: true }).decode(b); }")

internal val encodeUtf8Bytes: (String) -> dynamic =
    js("function(s) { return new TextEncoder().encode(s); }")

internal val makeMediaRecorder: (dynamic) -> dynamic =
    js("function(s) { return new MediaRecorder(s); }")

internal val stopMediaTracks: (dynamic) -> Unit =
    js("function(s) { s.getTracks().forEach(function(t) { t.stop(); }); }")

internal val makeNotification: (String, String) -> dynamic =
    js("function(t, b) { return new Notification(t, { body: b }); }")

internal val formatLocalInput: (Double) -> String =
    js("function(ms) { return new Date(ms - new Date(ms).getTimezoneOffset() * 60000).toISOString().slice(0, 16); }")

internal val showConfirm: (String) -> Boolean =
    js("function(m) { return window.confirm(m); }")

internal val showPromptSimple: (String) -> String? =
    js("function(m) { return window.prompt(m); }")

internal val showPromptDefault: (String, String) -> String? =
    js("function(m, d) { return window.prompt(m, d); }")

internal val revokeLater: (String) -> Unit =
    js("function(u) { window.setTimeout(function() { URL.revokeObjectURL(u); }, 1000); }")

internal val mathCeil: (dynamic) -> Int =
    js("function(v) { return Math.ceil(v); }")

internal val randomVaultBytes: (Int) -> dynamic =
    js("function(n) { return window.crypto.getRandomValues(new Uint8Array(n)); }")

internal val randomUuidJs: () -> String =
    js("function() { return window.crypto.randomUUID(); }")

internal fun jsObj(init: (dynamic) -> Unit): dynamic {
    val obj = js("({})")
    init(obj)
    return obj
}
