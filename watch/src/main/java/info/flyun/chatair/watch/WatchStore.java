package info.flyun.chatair.watch;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import okhttp3.HttpUrl;

/** Service preferences and a separate local conversation store. */
final class WatchStore {
    static final String[] PROVIDERS = {"openai","deepseek","gemini","claude"};
    static final String[] TITLES = {"OpenAI / 兼容接口","DeepSeek","Gemini","Claude"};
    static String title(String provider){
        for(int i=0;i<PROVIDERS.length;i++)if(PROVIDERS[i].equals(provider))return TITLES[i];
        return provider==null?"":provider;
    }
    private static final String ALIAS="chatair.watch.api.1";
    final SharedPreferences prefs;
    final ChatHistory chats;
    WatchStore(Context c) {
        prefs=c.getSharedPreferences("watch",Context.MODE_PRIVATE);
        chats=new ChatHistory(c,prefs);
    }

    static final class Turn {
        final String mode, question, thread;
        long id;
        String body="",speaker="ChatAir";
        String parentThread;
        // Per-thread model override first persisted with the conversation row.
        String modelProvider="",modelModel="";
        // Only the open answer may refer to this. ChatHistory explicitly persists question and body.
        transient String thought="";
        transient boolean thoughtExpanded;
        boolean partial, saved;
        Turn(String mode,String question,String thread) {
            this.mode=mode; this.question=question;
            this.thread=thread==null?UUID.randomUUID().toString():thread;
        }
    }

    Reasoning reasoning(){return new Reasoning(prefs.getString("effort","max"),enabled("showThoughts",false));}
    int replySpeed(){return ReplyPace.speed(prefs.getInt("replySpeed",1));}
    String provider(){return prefs.getString("provider","openai");}
    String base(String p){return prefs.getString("base."+p,WatchApi.defaultBase(p));}
    String model(String p){return prefs.getString("model."+p,WatchApi.defaultModel(p));}
    boolean enabled(String key,boolean fallback){return prefs.getBoolean(key,fallback);}
    boolean hasKey(String p){return !prefs.getString("key."+p,"").isEmpty();}
    String voiceId(){return prefs.getString("live.voice.id","");}
    String voiceName(){return prefs.getString("live.voice.name","服务默认");}
    void voice(String id,String name){
        prefs.edit().putString("live.voice.id",id).putString("live.voice.name",name).apply();
    }

    private static final String LOCAL_VOICES="live.voice.local";
    Map<String,String> localVoices(){
        Map<String,String> result=new LinkedHashMap<>();
        String saved=prefs.getString(LOCAL_VOICES,"{}");
        try{
            com.google.gson.JsonObject rows=com.google.gson.JsonParser.parseString(saved).getAsJsonObject();
            for(String id:rows.keySet())result.put(id,ServiceApi.text(rows,id));
        }catch(RuntimeException malformed){result.clear();}
        return result;
    }
    void localVoice(String id,String label){
        com.google.gson.JsonObject rows=new com.google.gson.JsonObject();
        for(Map.Entry<String,String> e:localVoices().entrySet())
            if(!id.equals(e.getKey()))rows.addProperty(e.getKey(),e.getValue());
        if(label!=null)rows.addProperty(id,label);
        SharedPreferences.Editor edit=prefs.edit().putString(LOCAL_VOICES,rows.toString());
        if(label==null && id.equals(voiceId()))edit.remove("live.voice.id").remove("live.voice.name");
        edit.apply();
    }
    private void clearVoices(SharedPreferences.Editor edit){
        edit.remove("live.voice.id").remove("live.voice.name").remove(LOCAL_VOICES);
    }
    void removeKey(String provider){
        SharedPreferences.Editor edit=prefs.edit().remove("key."+provider);
        if("live".equals(provider))clearVoices(edit);
        edit.apply();
    }

    static boolean validUrl(String base) {
        HttpUrl u=HttpUrl.parse(base);
        return u!=null && (u.isHttps() || "127.0.0.1".equals(u.host()) || "localhost".equals(u.host()))
                && u.username().isEmpty() && u.password().isEmpty() && u.query()==null && u.fragment()==null;
    }

    private static SecretKey secret(boolean create) throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        SecretKey old=(SecretKey)ks.getKey(ALIAS,null);
        if(old!=null || !create) return old;
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return gen.generateKey();
    }
    private static byte[] scope(String p,String url) {
        return (p+"\n"+url).getBytes(StandardCharsets.UTF_8);
    }
    String readKey(String p,String requestUrl) throws Exception {
        String value=prefs.getString("key."+p,"");
        if(value.isEmpty()) return "";
        String[] pair=value.split(":",2);
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,secret(false),new GCMParameterSpec(128, Base64.decode(pair[0],Base64.NO_WRAP)));
        // Authenticate the exact destination captured by this request, even after a settings change.
        c.updateAAD(scope(p,requestUrl));
        return new String(c.doFinal(Base64.decode(pair[1],Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }
    void configure(String p,String url,String model,String key,boolean clear) throws Exception {
        if(!validUrl(url)) throw new IllegalArgumentException("url");
        SharedPreferences.Editor edit=prefs.edit();
        // Never forward the previous key to a different service after the address changes.
        if(clear || !url.equals(base(p))) edit.remove("key."+p);
        if("live".equals(p) && (clear || !url.equals(base(p)) || (!key.isEmpty() && hasKey(p))))
            clearVoices(edit);
        if(!key.isEmpty()) {
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.ENCRYPT_MODE,secret(true));
            c.updateAAD(scope(p,url));
            byte[] value=c.doFinal(key.getBytes(StandardCharsets.UTF_8));
            edit.putString("key."+p,Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+":"
                    +Base64.encodeToString(value,Base64.NO_WRAP));
        }
        if(Arrays.asList(PROVIDERS).contains(p))
            edit.putString("provider",p).putBoolean("configured",true);
        edit.putString("base."+p,url).putString("model."+p,model).apply();
    }
}
