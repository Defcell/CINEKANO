package de.defcell.cinekano;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import de.defcell.cinekano.core.SiteClient;

/** Only encrypted, app-private session cookies; no passwords or plaintext fallback. */
final class SessionStore {
    private final SharedPreferences prefs;private final String alias;private final ExecutorService io=Executors.newSingleThreadExecutor();
    SessionStore(Context context){prefs=context.getSharedPreferences("encrypted_session",Context.MODE_PRIVATE);alias=context.getPackageName()+".session.v1";}
    private SecretKey key()throws Exception{KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);if(store.containsAlias(alias))return ((KeyStore.SecretKeyEntry)store.getEntry(alias,null)).getSecretKey();KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");generator.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());return generator.generateKey();}
    static byte[] encrypt(SecretKey key,String text,String identity)throws Exception{Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key);cipher.updateAAD(identity.getBytes(StandardCharsets.UTF_8));byte[] payload=cipher.doFinal(text.getBytes(StandardCharsets.UTF_8)),iv=cipher.getIV();byte[] sealed=new byte[1+iv.length+payload.length];sealed[0]=(byte)iv.length;System.arraycopy(iv,0,sealed,1,iv.length);System.arraycopy(payload,0,sealed,1+iv.length,payload.length);return sealed;}
    static String decrypt(SecretKey key,byte[] sealed,String identity)throws Exception{int length=sealed[0]&255;if(length!=12||sealed.length<length+17)throw new java.security.GeneralSecurityException();Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,sealed,1,length));cipher.updateAAD(identity.getBytes(StandardCharsets.UTF_8));return new String(cipher.doFinal(sealed,1+length,sealed.length-1-length),StandardCharsets.UTF_8);}
    String load(){String sealed=prefs.getString("sealed","");if(sealed.isBlank())return "";try{return decrypt(key(),Base64.decode(sealed,Base64.NO_WRAP),alias);}catch(Exception invalid){prefs.edit().clear().commit();return "";}}
    void save(SiteClient site){io.execute(()->{try{String snapshot=site.exportSession();if(snapshot.isBlank())prefs.edit().clear().commit();else prefs.edit().putString("sealed",Base64.encodeToString(encrypt(key(),snapshot,alias),Base64.NO_WRAP)).commit();}catch(Exception unavailable){prefs.edit().clear().commit();}});}
}
