package cn.yunjian.notes;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
/** Offline fixture compiled only into the isolated QA build. */
final class Transport {
 static final boolean TEST=true;
 static JSONObject call(Context c,JSONObject q)throws Exception{
    String op=q.getString("Op");
    JSONObject out=new JSONObject();
    String rev=Cloud.data(c).getString("testRev","1");
    switch(op){
     case "reset":return Cloud.nativeCall(c,q);
     case "login":Thread.sleep(200);return out.put("stage","code");
     case "verify":
        if(q.optString("Answer").equals("sms"))return out.put("stage","sms");
        return out.put("session",new JSONObject().put("Cookies","test-only").put("Trust","test-only"));
     case "connect":
        if(!"test-only".equals(q.getJSONObject("Session").getString("Trust"))||rev.equals("expired"))return out.put("error","expired");
        return out.put("session",q.getJSONObject("Session"));
     case "vaults":return out.put("items",new JSONArray().put(new JSONObject().put("name","笔记").put("id","main")).put(new JSONObject().put("name","阅读摘录").put("id","read")));
     case "list":
        JSONArray rows=new JSONArray();
        if(q.getString("ID").equals("sub")) rows.put(entry("灵感.base","a",rev)).put(entry("画板.canvas","b",rev));
        else {
          rows.put(new JSONObject().put("id","sub").put("dir",true).put("name","归档"));
          rows.put(entry("你好.md","hello",rev)).put(entry("会议记录.md","meeting",rev));
          if(!rev.equals("3")) rows.put(entry("手记.md","journal",rev));
        }
        return out.put("items",rows);
     case "get":
        Thread.sleep(250);
        try(FileOutputStream o=new FileOutputStream(new File(c.getCacheDir(),"incoming"))){o.write(body(q.getString("ID"),rev));}
    }
    return out;
 }
 static byte[] body(String id,String rev){return ("# Example "+id+" "+rev+"\n").getBytes(StandardCharsets.UTF_8);}
 static JSONObject entry(String name,String id,String rev)throws Exception {
    return new JSONObject().put("id",id).put("name",name).put("version",id+rev).put("size",body(id,rev).length);
 }
}
