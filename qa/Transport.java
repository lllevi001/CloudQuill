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
     case "folders":
     case "list":
        JSONArray rows=new JSONArray();
        String id=q.getString("ID");
        switch(id){
          case "":
            rows.put(folder("工作","work")).put(folder("个人","personal")).put(folder("Obsidian","app"));
            break;
          case "work":
            rows.put(folder("资料","docs")).put(folder("空文件夹","empty")).put(entry("计划.txt","plan",rev));
            break;
          case "personal":rows.put(folder("资料","private"));break;
          case "docs":rows.put(folder("归档","archive")).put(entry("清单.csv","sheet",rev));break;
          case "archive":rows.put(entry("说明.txt","info",rev));break;
          case "private":rows.put(entry("旅行.txt","trip",rev));break;
          case "empty":break;
          case "app":rows.put(folder("笔记","main")).put(folder("阅读摘录","read"));break;
          case "main":
          case "read":
            rows.put(folder("归档",id+"-sub"));
            rows.put(entry("你好.md","hello",rev)).put(entry("会议记录.md","meeting",rev));
            if(!rev.equals("3"))rows.put(entry("手记.md","journal",rev));
            break;
          case "main-sub":
          case "read-sub":rows.put(entry("灵感.base","a",rev)).put(entry("画板.canvas","b",rev));break;
          default:return out.put("error","partial");
        }
        if(op.equals("folders")){
          for(int i=rows.length()-1;i>=0;i--)if(!rows.getJSONObject(i).optBoolean("dir"))rows.remove(i);
        }
        return out.put("items",rows);
     case "get":
        Thread.sleep(250);
        try(FileOutputStream o=new FileOutputStream(new File(c.getCacheDir(),"incoming"))){o.write(body(q.getString("ID"),rev));}
    }
    return out;
 }
 static byte[] body(String id,String rev){return ("# Example "+id+" "+rev+"\n").getBytes(StandardCharsets.UTF_8);}
 static JSONObject folder(String name,String id)throws Exception {
    return new JSONObject().put("name",name).put("id",id).put("dir",true);
 }
 static JSONObject entry(String name,String id,String rev)throws Exception {
    return new JSONObject().put("id",id).put("name",name).put("version",id+rev).put("size",body(id,rev).length);
 }
}
