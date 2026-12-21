package oneapp

import com.codewithrish.pdfreader.multiplatform.PrivatePhotoItem
import com.codewithrish.pdfreader.multiplatform.PrivateVaultCatalog
import com.codewithrish.pdfreader.multiplatform.PrivateVaultEnvelope
import com.codewithrish.pdfreader.multiplatform.WorkspaceGallerySort
import com.codewithrish.pdfreader.multiplatform.formatFileSizeBytes
import kotlin.js.Date
import kotlin.js.Promise
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.await
import kotlinx.coroutines.launch

private external val indexedDB: dynamic

/**
 * Isolated AES-256-GCM encrypted Private Gallery vault for browsers using Web Crypto API +
 * a dedicated IndexedDB database (`one-app-private-vault`), matching Android's envelope format:
 * [version: 1 byte][nonce: 12 bytes][ciphertext + 16-byte tag] with AAD = item id/label.
 */
internal class VaultWeb {
    private val scope = MainScope()
    private val catalog = PrivateVaultCatalog()
    private var key: dynamic = null
    private var items: List<PrivatePhotoItem> = emptyList()
    private var db: VaultDb? = null
    private var initialized = false
    private var previewUrls: MutableList<String> = mutableListOf()
    private var lightboxOpener: (String, List<String>, Int) -> Unit = { _, _, _ -> }

    fun attach(openLightbox: (title: String, urls: List<String>, index: Int) -> Unit) {
        lightboxOpener = openLightbox
        element("vault-unlock-btn").onclick = { handleUnlock() }
        element("vault-lock-btn").onclick = { lock() }
        element("vault-search").oninput = { renderGrid(openLightbox) }
        element("vault-favs").onchange = { renderGrid(openLightbox) }
        element("vault-sort").onchange = { renderGrid(openLightbox) }
        element("vault-files").onchange = {
            val picker = element("vault-files")
            val files = List(picker.files.length as Int) { picker.files.item(it) }
            picker.value = ""
            if (files.isNotEmpty() && key != null) importImages(files, openLightbox)
        }
        document.addEventListener("visibilitychange", {
            if (document.hidden == true && key != null) lock()
        })
        js("window").addEventListener("blur", { if (key != null) lock() })
        scope.launch {
            runCatching {
                val opened = VaultDb.open()
                db = opened
                val salt = opened.get("salt")
                val verifier = opened.get("verifier")
                initialized = salt != null && verifier != null
                element("vault-confirm-wrap").hidden = initialized
                element("vault-unlock-btn").textContent = if (initialized) "Unlock" else "Create vault"
                element("vault-lock-title").textContent = if (initialized) "Private gallery is locked" else "Set up private gallery"
            }.onFailure {
                setStatus("Encrypted browser storage is unavailable.")
            }
        }
    }

    fun lock() {
        key = null
        items = emptyList()
        previewUrls.forEach { URL.revokeObjectURL(it) }
        previewUrls.clear()
        element("vault-grid").replaceChildren()
        element("vault-open-panel").hidden = true
        element("vault-locked-panel").hidden = false
        element("vault-pass").value = ""
        element("vault-pass-confirm").value = ""
        setStatus("Locked.")
    }

    private fun handleUnlock() {
        val database = db ?: return setStatus("Vault storage unavailable.")
        val pass = element("vault-pass").value as String
        val confirm = element("vault-pass-confirm").value as String
        if (pass.length < 4) return setStatus("Use a passphrase of at least 4 characters.")
        if (!initialized && pass != confirm) return setStatus("Passphrases do not match.")
        scope.launch {
            try {
                if (!initialized) {
                    val salt = randomBytes(PrivateVaultEnvelope.SALT_BYTES)
                    val derived = deriveAesKey(pass, salt)
                    val verifier = encryptEnvelope(derived, utf8Bytes("oneapp-vault-v1"), "verifier")
                    val emptyIndex = encryptEnvelope(derived, utf8Bytes(catalog.encode(emptyList())), "catalog")
                    database.put("salt", salt)
                    database.put("verifier", verifier)
                    database.put("catalog", emptyIndex)
                    initialized = true
                    key = derived
                    items = emptyList()
                    element("vault-confirm-wrap").hidden = true
                    element("vault-unlock-btn").textContent = "Unlock"
                    element("vault-lock-title").textContent = "Private gallery is locked"
                } else {
                    val salt = database.get("salt") ?: throw IllegalStateException("Vault salt missing.")
                    val verifier = database.get("verifier") ?: throw IllegalStateException("Vault verifier missing.")
                    val derived = deriveAesKey(pass, salt)
                    val check = decodeUtf8(decryptEnvelope(derived, verifier, "verifier"))
                    if (check != "oneapp-vault-v1") throw IllegalArgumentException("Incorrect passphrase.")
                    val encoded = database.get("catalog")
                    items = if (encoded != null) {
                        catalog.decode(decodeUtf8(decryptEnvelope(derived, encoded, "catalog")))
                    } else emptyList()
                    key = derived
                }
                element("vault-pass").value = ""
                element("vault-pass-confirm").value = ""
                element("vault-locked-panel").hidden = true
                element("vault-open-panel").hidden = false
                setStatus("")
                renderGrid(lightboxOpener)
            } catch (_: Throwable) {
                setStatus("Incorrect passphrase or vault unavailable.")
            }
        }
    }

    private fun importImages(files: List<dynamic>, openLightbox: (String, List<String>, Int) -> Unit) {
        val activeKey = key ?: return
        val database = db ?: return
        scope.launch {
            var imported = 0
            val added = mutableListOf<PrivatePhotoItem>()
            for (file in files) {
                try {
                    val buffer = (file.arrayBuffer() as Promise<dynamic>).await()
                    val size = (file.size as Number).toInt()
                    if (size <= 0 || size > PrivateVaultEnvelope.MAX_PHOTO_BYTES) continue
                    val id = randomUuid()
                    val encrypted = encryptEnvelope(activeKey, makeUint8Array(buffer), id)
                    database.put("photo:$id", encrypted)
                    added += PrivatePhotoItem(id, (file.name as String).take(200), size, false, Date.now().toLong())
                    imported++
                } catch (_: Throwable) {
                    // Continue remaining files.
                }
            }
            if (added.isNotEmpty()) {
                items = added + items
                val encoded = encryptEnvelope(activeKey, utf8Bytes(catalog.encode(items)), "catalog")
                database.put("catalog", encoded)
            }
            renderGrid(openLightbox)
            workspaceStatus("Imported $imported of ${files.size} private image(s).")
        }
    }

    private fun renderGrid(openLightbox: (String, List<String>, Int) -> Unit) {
        val activeKey = key ?: return
        val database = db ?: return
        previewUrls.forEach { URL.revokeObjectURL(it) }
        previewUrls.clear()
        val grid = element("vault-grid")
        grid.replaceChildren()
        val sort = WorkspaceGallerySort.valueOf(element("vault-sort").value as String)
        val filtered = catalog.filter(items, element("vault-search").value as String, element("vault-favs").checked as Boolean, sort)
        if (filtered.isEmpty()) {
            val empty = document.createElement("p")
            empty.className = "muted"
            empty.textContent = "No private images yet."
            grid.appendChild(empty)
            return
        }
        scope.launch {
            val resolvedUrls = mutableListOf<Pair<PrivatePhotoItem, String>>()
            for (item in filtered) {
                runCatching {
                    val enc = database.get("photo:${item.id}") ?: return@runCatching
                    val plain = decryptEnvelope(activeKey, enc, item.id)
                    val url = URL.createObjectURL(makeBlobPlain(arrayOf(plain))) as String
                    previewUrls += url
                    resolvedUrls += item to url
                }
            }
            if (key !== activeKey) return@launch
            val urlsOnly = resolvedUrls.map { it.second }
            resolvedUrls.forEachIndexed { idx, (item, url) ->
                val tile = document.createElement("div")
                tile.className = "media-tile"
                val img = document.createElement("img")
                img.src = url
                img.alt = "Private image"
                img.onclick = { openLightbox("Private image", urlsOnly, idx) }
                tile.appendChild(img)
                val meta = document.createElement("div")
                meta.className = "media-meta"
                val title = document.createElement("span")
                title.textContent = "${if (item.favorite) "♥ " else ""}${item.name} · ${formatFileSizeBytes(item.bytes.toLong())}"
                meta.appendChild(title)
                val row = document.createElement("div")
                row.className = "row-actions"
                appendButton(row, if (item.favorite) "Unfav" else "Fav", "secondary") {
                    scope.launch {
                        items = items.map { if (it.id == item.id) it.copy(favorite = !it.favorite) else it }
                        database.put("catalog", encryptEnvelope(activeKey, utf8Bytes(catalog.encode(items)), "catalog"))
                        renderGrid(openLightbox)
                    }
                }
                appendButton(row, "Delete", "secondary danger") {
                    if (confirmPrompt("Delete this private copy permanently?")) scope.launch {
                        items = items.filterNot { it.id == item.id }
                        database.put("catalog", encryptEnvelope(activeKey, utf8Bytes(catalog.encode(items)), "catalog"))
                        database.delete("photo:${item.id}")
                        renderGrid(openLightbox)
                    }
                }
                meta.appendChild(row)
                tile.appendChild(meta)
                grid.appendChild(tile)
            }
        }
    }

    private fun setStatus(text: String) {
        element("vault-status").textContent = text
    }
}

private suspend fun deriveAesKey(passphrase: String, salt: dynamic): dynamic {
    val subtle = js("window.crypto.subtle")
    val baseKey = (subtle.importKey("raw", utf8Bytes(passphrase), js("{ name: 'PBKDF2' }"), false, arrayOf("deriveKey")) as Promise<dynamic>).await()
    val algo = jsObj {
        it.name = "PBKDF2"
        it.salt = salt
        it.iterations = 210000
        it.hash = "SHA-256"
    }
    val keyType = jsObj {
        it.name = "AES-GCM"
        it.length = 256
    }
    return (subtle.deriveKey(algo, baseKey, keyType, false, arrayOf("encrypt", "decrypt")) as Promise<dynamic>).await()
}

private suspend fun encryptEnvelope(key: dynamic, data: dynamic, label: String): dynamic {
    val nonce = randomBytes(PrivateVaultEnvelope.NONCE_BYTES)
    val aad = utf8Bytes(label)
    val params = jsObj {
        it.name = "AES-GCM"
        it.iv = nonce
        it.additionalData = aad
    }
    val encrypted = (js("window.crypto.subtle").encrypt(params, key, data) as Promise<dynamic>).await()
    val cipher = makeUint8Array(encrypted)
    val nonceLen = nonce.length as Int
    val cipherLen = cipher.length as Int
    val out = makeUint8ArraySized(1 + nonceLen + cipherLen)
    out[0] = PrivateVaultEnvelope.VERSION
    out.set(nonce, 1)
    out.set(cipher, 1 + nonceLen)
    return out
}

private suspend fun decryptEnvelope(key: dynamic, envelope: dynamic, label: String): dynamic {
    val bytes = makeUint8Array(envelope)
    val len = bytes.length as Int
    require(len >= 1 + PrivateVaultEnvelope.NONCE_BYTES + PrivateVaultEnvelope.TAG_BYTES) { "Invalid vault data." }
    require((bytes[0] as Number).toInt() == PrivateVaultEnvelope.VERSION.toInt()) { "Invalid vault version." }
    val nonce = bytes.slice(1, 1 + PrivateVaultEnvelope.NONCE_BYTES)
    val cipher = bytes.slice(1 + PrivateVaultEnvelope.NONCE_BYTES)
    val aad = utf8Bytes(label)
    val params = jsObj {
        it.name = "AES-GCM"
        it.iv = nonce
        it.additionalData = aad
    }
    return (js("window.crypto.subtle").decrypt(params, key, cipher) as Promise<dynamic>).await()
}

private fun randomBytes(count: Int): dynamic = randomVaultBytes(count)
private fun utf8Bytes(text: String): dynamic = encodeUtf8Bytes(text)
private fun randomUuid(): String = randomUuidJs()

private class VaultDb(private val db: dynamic) {
    suspend fun get(key: String): dynamic = Promise<dynamic> { resolve, reject ->
        val req = db.transaction("vault", "readonly").objectStore("vault").get(key)
        req.onsuccess = { resolve(req.result) }
        req.onerror = { reject(IllegalStateException("Vault read failed.")) }
    }.await()

    suspend fun put(key: String, value: dynamic): Unit = Promise<Unit> { resolve, reject ->
        val tx = db.transaction("vault", "readwrite")
        tx.oncomplete = { resolve(Unit) }
        tx.onabort = { reject(IllegalStateException("Vault write failed.")) }
        tx.objectStore("vault").put(value, key)
    }.await()

    suspend fun delete(key: String): Unit = Promise<Unit> { resolve, reject ->
        val tx = db.transaction("vault", "readwrite")
        tx.oncomplete = { resolve(Unit) }
        tx.onabort = { reject(IllegalStateException("Vault delete failed.")) }
        tx.objectStore("vault").delete(key)
    }.await()

    companion object {
        suspend fun open(): VaultDb = Promise<VaultDb> { resolve, reject ->
            val req = indexedDB.open("one-app-private-vault", 1)
            req.onupgradeneeded = { req.result.createObjectStore("vault") }
            req.onsuccess = { resolve(VaultDb(req.result)) }
            req.onerror = { reject(IllegalStateException("Vault storage unavailable.")) }
        }.await()
    }
}
