package com.akinachan.ecard.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyInfo
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import android.util.AtomicFile
import com.akinachan.ecard.iso7816.hex
import com.akinachan.ecard.iso7816.hexBytes
import com.akinachan.ecard.model.CardFile
import com.akinachan.ecard.model.CardSummary
import com.akinachan.ecard.model.CardWallet
import com.akinachan.ecard.model.FileKind
import com.akinachan.ecard.model.HceCard
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec

/** Single-process multi-card repository; every field including artwork is inside the encrypted envelope. */
class CardStore private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val file = AtomicFile(File(appContext.noBackupFilesDir, "hce-cards.enc"))
    private var cached: CardWallet = CardWallet()
    private var loaded = false
    private val alias = "ecard.hce.aes.v1"
    private val aad = "ecard-hce-envelope-v1".toByteArray(Charsets.UTF_8)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        var key = ks.getKey(alias, null) as? SecretKey
        if (key == null) {
            fun generate(strongBox: Boolean): SecretKey {
                val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .setIsStrongBoxBacked(strongBox)
                    .build()
                return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                    .apply { init(spec) }
                    .generateKey()
            }
            key = try { generate(true) } catch (_: StrongBoxUnavailableException) { generate(false) }
        }
        val info = SecretKeyFactory.getInstance(key.algorithm, "AndroidKeyStore")
            .getKeySpec(key, KeyInfo::class.java) as KeyInfo
        check(
            info.securityLevel == KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT ||
                info.securityLevel == KeyProperties.SECURITY_LEVEL_STRONGBOX
        ) {
            "此设备没有可用的硬件密钥存储，不能安全保存卡片"
        }
        return key
    }

    @Synchronized fun loadWallet(): CardWallet {
        ensureLoaded()
        return cached.detached()
    }

    @Synchronized fun load(): HceCard? {
        ensureLoaded()
        return cached.activeCard?.detached()
    }

    @Synchronized fun loadActiveForEmulation(overrideCardId: String? = null): HceCard? {
        ensureLoaded()
        val chosen = if (overrideCardId != null) {
            cached.cards.find { it.id == overrideCardId } ?: cached.activeCard
        } else {
            cached.activeCard
        }
        return chosen?.detachedWithoutArtwork()
    }

    @Synchronized fun loadCardSummaries(): List<CardSummary> {
        ensureLoaded()
        return cached.cards.mapIndexed { index, card ->
            CardSummary(
                id = card.id,
                displayName = card.displayName,
                uid = card.uid,
                ats = card.ats,
                hasArtwork = card.artwork?.isNotEmpty() == true,
                artworkHash = card.artwork?.contentHashCode() ?: 0,
                colorIndex = index
            )
        }
    }

    @Synchronized fun loadArtwork(cardId: String): ByteArray? {
        ensureLoaded()
        return cached.cards.find { it.id == cardId }?.artwork?.takeIf { it.isNotEmpty() }?.copyOf()
    }

    private fun ensureLoaded() {
        if (!loaded) {
            cached = if (file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()) {
                val envelope = file.readFully()
                check(envelope.size >= 30 && envelope[0] == 1.toByte()) { "卡片存储格式无效" }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, envelope.copyOfRange(1, 13)))
                cipher.updateAAD(aad)
                decodeWallet(JSONObject(cipher.doFinal(envelope.copyOfRange(13, envelope.size)).toString(Charsets.UTF_8)))
            } else {
                CardWallet()
            }
            loaded = true
        }
    }

    @Synchronized fun saveWallet(wallet: CardWallet) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(aad)
        val encrypted = cipher.doFinal(encodeWallet(wallet).toString().toByteArray(Charsets.UTF_8))
        val stream = file.startWrite()
        try {
            stream.write(byteArrayOf(1) + cipher.iv + encrypted)
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
        cached = wallet.detached()
        loaded = true
    }

    @Synchronized fun add(card: HceCard) {
        val wallet = loadWallet()
        saveWallet(CardWallet(wallet.cards + card.detached(), card.id))
    }

    @Synchronized fun replace(cardId: String, replacement: HceCard) {
        val wallet = loadWallet()
        saveWallet(wallet.replaceCard(cardId, replacement))
    }

    @Synchronized fun select(cardId: String) {
        val wallet = loadWallet()
        if (wallet.cards.any { it.id == cardId } && wallet.selectedId != cardId) {
            saveWallet(wallet.copy(selectedId = cardId))
        }
    }

    @Synchronized fun rename(cardId: String, newName: String) {
        val wallet = loadWallet()
        val target = wallet.cards.find { it.id == cardId } ?: error("卡片已删除")
        target.displayName = newName.trim().ifEmpty { "HCE卡" }
        saveWallet(wallet)
    }

    @Synchronized fun updateAts(cardId: String, ats: String) {
        val wallet = loadWallet()
        val target = wallet.cards.find { it.id == cardId } ?: error("卡片已删除")
        target.ats = ats
        saveWallet(wallet)
    }

    @Synchronized fun artwork(cardId: String, bytes: ByteArray?) {
        val wallet = loadWallet()
        val target = wallet.cards.find { it.id == cardId } ?: error("卡片已删除")
        target.artwork = bytes?.copyOf()
        saveWallet(wallet)
    }

    /** Merges only emulated files so an RF session cannot overwrite UI artwork or other cards. */
    @Synchronized fun updateFiles(session: HceCard) {
        val wallet = loadWallet()
        val target = wallet.cards.find { it.id == session.id } ?: error("卡片已替换")
        target.files.clear()
        target.files.addAll(session.files.map { it.detached() })
        saveWallet(wallet)
    }

    @Synchronized fun delete(cardId: String) {
        val wallet = loadWallet()
        val remaining = wallet.cards.filterNot { it.id == cardId }
        if (remaining.isEmpty()) {
            deleteAll()
        } else {
            val nextSelected = if (wallet.selectedId == cardId) remaining.first().id else wallet.selectedId
            saveWallet(CardWallet(remaining, nextSelected))
        }
    }

    @Synchronized fun deleteAll() {
        file.delete()
        cached = CardWallet()
        loaded = true
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) } }
    }

    private fun encodeWallet(wallet: CardWallet): JSONObject = JSONObject().apply {
        put("version", 1)
        put("selectedId", wallet.selectedId ?: JSONObject.NULL)
        put("cards", JSONArray().apply {
            wallet.cards.forEach { put(encodeCard(it)) }
        })
    }

    private fun encodeCard(card: HceCard): JSONObject = JSONObject().apply {
        put("id", card.id)
        put("name", card.displayName)
        put("addedAt", card.addedAt)
        put("uid", card.uid)
        put("ats", card.ats)
        put("profileId", card.profileId)
        put("artwork", card.artwork?.hex() ?: JSONObject.NULL)
        put("files", JSONArray().apply {
            card.files.forEach { f ->
                put(JSONObject().apply {
                    put("path", f.path)
                    put("kind", f.kind.name)
                    put("bytes", f.bytes.hex())
                    put("records", JSONArray(f.records.map { it.hex() }))
                    put("fci", f.fci.hex())
                    put("sw", f.readStatus)
                    put("available", f.available)
                    put("dfName", f.directoryName?.hex() ?: JSONObject.NULL)
                    put("sfi", f.sfi ?: JSONObject.NULL)
                })
            }
        })
    }

    private fun decodeWallet(json: JSONObject): CardWallet {
        if (json.getInt("version") != 1) error("不支持的卡片存储版本")
        val array = json.getJSONArray("cards")
        val cards = (0 until array.length()).map { i -> decodeCard(array.getJSONObject(i)) }
        val selectedId = if (json.isNull("selectedId")) null else json.getString("selectedId")
        return CardWallet(cards, selectedId)
    }

    private fun decodeCard(json: JSONObject): HceCard {
        val profileId = json.optString("profileId", CardProfileRepository.DEFAULT_PROFILE_ID)
            .ifBlank { CardProfileRepository.DEFAULT_PROFILE_ID }
        val array = json.getJSONArray("files")
        val files = (0 until array.length()).map { i ->
            val f = array.getJSONObject(i)
            val records = f.getJSONArray("records")
            CardFile(
                path = f.getString("path"),
                kind = FileKind.valueOf(f.getString("kind")),
                bytes = hexBytes(f.getString("bytes")),
                records = (0 until records.length()).map { hexBytes(records.getString(it)) }.toMutableList(),
                fci = hexBytes(f.getString("fci")),
                readStatus = f.getInt("sw"),
                available = f.getBoolean("available"),
                directoryName = if (f.isNull("dfName")) null else hexBytes(f.getString("dfName")),
                sfi = if (f.isNull("sfi")) null else f.getInt("sfi")
            )
        }.toMutableList()
        CardProfileRepository.getProfile(appContext, profileId).applyTo(files)
        return HceCard(
            displayName = json.getString("name").trim().ifEmpty { "HCE卡" },
            addedAt = json.getLong("addedAt"),
            artwork = if (json.isNull("artwork")) null else hexBytes(json.getString("artwork")),
            files = files,
            id = json.getString("id"),
            uid = json.getString("uid"),
            ats = json.optString("ats", ""),
            profileId = profileId
        )
    }

    companion object {
        @Volatile private var instance: CardStore? = null

        fun get(context: Context): CardStore = instance ?: synchronized(this) {
            instance ?: CardStore(context.applicationContext).also { instance = it }
        }
    }
}
