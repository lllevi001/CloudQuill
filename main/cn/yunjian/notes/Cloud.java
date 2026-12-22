package cn.yunjian.notes;

import android.content.*;
import android.security.keystore.*;
import android.util.Base64;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.*;

final class Cloud {
    private static final String KEY = "cn.yunjian.session.v1";
    private static native byte[] invoke(byte[] input);
    static { System.loadLibrary("yun"); }

    static SharedPreferences data(Context c) {
        return c.getSharedPreferences("vault",Context.MODE_PRIVATE);
    }
    static class Failure extends IOException {
        final String code;
        Failure(String code) {super(code);this.code=code;}
    }
    static String message(String reason) {
        switch(reason) {
            case "network":return "网络连接中断，请检查网络后重试。";
            case "denied":return "登录被拒绝，请检查 Apple 账户和密码。";
            case "expired":return "登录已过期，请重新登录后继续同步。";
            case "limit":return "请求过于频繁，请稍后再试。";
            case "code":return "验证码无效或已过期，请重新登录。";
            case "service":return "Apple 登录服务暂不可用（503），请稍后重试。";
            case "approval":return "请检查 iCloud 网页访问权限和受信设备上的批准提示。";
            case "partial":return "未能完整读取 iCloud 项目，请稍后重试。";
            case "space":return "缓存空间不足。请腾出手机空间后重试。";
            case "tls":return "无法验证服务器身份，请检查系统时间和网络。";
            case "storage":return "无法读写本机目录，请检查空间或重新授权文件夹。";
            case "local":return "请选择手机内部存储中的文件夹，建议使用 Documents。";
            case "key":return "无法读取加密会话，请重新登录。";
            case "busy":return "上次同步未完成，可点「立即同步」继续。";
            case "cancel":return "本次同步已停止，已下载的文件保留。";
            case "wait":return "等待非计费网络。需要时可以手动同步。";
            case "issues":return "部分文件已跳过，手机上的改动会保留。";
            case "schedule":return "系统未接受定时任务，请检查后台限制后重新开启。";
            default:return "暂时无法访问国区 iCloud，请检查网络或稍后重试。";
        }
    }
    static String reason(Throwable e) {
        if(e instanceof Failure) return ((Failure)e).code;
        if(e instanceof SecurityException || e instanceof IOException) return "storage";
        return "icloud";
    }
    static JSONObject request(String op,Object... args) throws JSONException {
        JSONObject q=new JSONObject().put("Op",op);
        for(int i=0;i<args.length;i+=2)q.put((String)args[i],args[i+1]);
        return q;
    }
    static JSONObject nativeCall(Context c,JSONObject q) throws Exception {
        q.put("Cache",c.getCacheDir().getAbsolutePath());
        byte[] src=q.toString().getBytes(StandardCharsets.UTF_8);
        byte[] out=null;
        try{
            out=invoke(src);
            if(out==null)throw new Failure("icloud");
            return new JSONObject(new String(out,StandardCharsets.UTF_8));
        }finally{
            Arrays.fill(src,(byte)0);
            if(out!=null) Arrays.fill(out,(byte)0);
        }
    }
    static JSONObject call(Context c,String op,Object... args) throws Exception {
        JSONObject result=Transport.call(c,request(op,args));
        if(result.has("error")) throw new Failure(result.getString("error"));
        return result;
    }
    static KeyStore keys() throws Exception {
        KeyStore k=KeyStore.getInstance("AndroidKeyStore");k.load(null);return k;
    }
    private static SecretKey key(boolean create)throws Exception{
        KeyStore keys=keys();
        if(keys.containsAlias(KEY))return (SecretKey)keys.getKey(KEY,null);
        if(!create)throw new Failure("key");
        KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build());
        return g.generateKey();
    }
    static void save(Context c,JSONObject session)throws Failure{
        try{
            Cipher a=Cipher.getInstance("AES/GCM/NoPadding");
            a.init(Cipher.ENCRYPT_MODE,key(true));
            byte[] body=a.doFinal(session.toString().getBytes(StandardCharsets.UTF_8));
            String box=Base64.encodeToString(a.getIV(),Base64.NO_WRAP)+"."+Base64.encodeToString(body,Base64.NO_WRAP);
            if(!data(c).edit().putString("box",box).remove("expired").commit())throw new IOException();
        }catch(Exception e){throw new Failure("key");}
    }
    static void connect(Context c)throws Exception {
        JSONObject s;
        try{
            String[] parts=data(c).getString("box","").split("[.]");
            Cipher a=Cipher.getInstance("AES/GCM/NoPadding");
            a.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
            s=new JSONObject(new String(a.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8));
        }catch(Exception e){throw new Failure("key");}
        JSONObject updated=call(c,"connect","Session",s).getJSONObject("session");
        save(c,updated);
    }
    static JSONObject folders(Context c,String parent,boolean reconnect)throws Exception{
        if(!reconnect){
            try{return call(c,"folders","ID",parent);}
            catch(Failure e){
                // A scheduled sync can close the shared connection between two taps.
                if(!e.code.equals("expired"))throw e;
            }
        }
        connect(c);
        return call(c,"folders","ID",parent);
    }
    static void reset(Context c, boolean logout) {
        try{call(c,"reset");}catch(Exception ignored){}
        if(logout){
            try{keys().deleteEntry(KEY);}catch(Exception ignored){}
            new File(c.getCacheDir(),"incoming").delete();
        }
    }
}
