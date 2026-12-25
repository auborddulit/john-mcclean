package io.github.auborddulit.johnmcclean.mail

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Range les secrets chiffrés (AES-256-GCM) sur le téléphone. La clé de chiffrement est créée par
 * Android Keystore et n'en sort jamais. Le nom de chaque secret est lié à son contenu chiffré :
 * on ne peut pas échanger deux secrets. Un secret illisible (clé perdue, fichier abîmé) vaut « absent ».
 */
class CoffreFort(contexte: Context, private val cle: () -> SecretKey = ::cleDuTelephone) {
    private val fichier = contexte.getSharedPreferences("coffre", Context.MODE_PRIVATE)

    /** Vrai si le secret est bien écrit sur le téléphone. */
    fun ecrire(nom: String, secret: String): Boolean {
        val chiffre = Chiffre.fermer(cle, nom, secret) ?: return false
        return fichier.edit().putString(nom, chiffre).commit()
    }

    fun lire(nom: String): String? = fichier.getString(nom, null)?.let { Chiffre.ouvrir(cle, nom, it) }

    /** Le secret tel qu'il est écrit, encore chiffré : de quoi voir s'il a changé. */
    fun empreinte(nom: String): String? = fichier.getString(nom, null)

    fun effacer(nom: String): Boolean = fichier.edit().remove(nom).commit()

    companion object {
        /** Les secrets rangés ici. */
        const val COMPTE = "compte"
        const val CLE_API = "cle-api"
        const val CONSIGNES = "consignes"
        /** La clé qui chiffre le contenu des mails triés (voir Stock). */
        const val CLE_DES_MAILS = "cle-des-mails"
        /** La liste de la version 0.1.9 et des précédentes, remplacée par Stock. */
        const val ANCIENNE_LISTE = "mails"
    }
}

/** Chiffre et déchiffre un texte (AES-256-GCM), lié à un nom. Un échec donne null, jamais une erreur. */
internal object Chiffre {
    private const val ALGORITHME = "AES/GCM/NoPadding"
    private const val TAILLE_IV = 12

    fun fermer(cle: () -> SecretKey, nom: String, texte: String): String? = sansErreur {
        val chiffreur = Cipher.getInstance(ALGORITHME)
        chiffreur.init(Cipher.ENCRYPT_MODE, cle())
        chiffreur.updateAAD(nom.toByteArray())
        Base64.encodeToString(chiffreur.iv + chiffreur.doFinal(texte.toByteArray()), Base64.NO_WRAP)
    }

    fun ouvrir(cle: () -> SecretKey, nom: String, chiffre: String): String? = sansErreur {
        val octets = Base64.decode(chiffre, Base64.NO_WRAP)
        val chiffreur = Cipher.getInstance(ALGORITHME)
        chiffreur.init(Cipher.DECRYPT_MODE, cle(), GCMParameterSpec(128, octets, 0, TAILLE_IV))
        chiffreur.updateAAD(nom.toByteArray())
        String(chiffreur.doFinal(octets, TAILLE_IV, octets.size - TAILLE_IV))
    }

    private fun sansErreur(travail: () -> String): String? = try {
        travail()
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: ProviderException) {
        null // le coffre d'Android ne répond pas
    } catch (_: IllegalArgumentException) {
        null
    }
}

private const val NOM_CLE = "john-mcclean"

private fun cleDuTelephone(): SecretKey = synchronized(NOM_CLE) {
    val magasin = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (magasin.getKey(NOM_CLE, null) as? SecretKey) ?: KeyGenerator
        .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        .apply {
            init(
                KeyGenParameterSpec.Builder(NOM_CLE, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build(),
            )
        }
        .generateKey()
}
