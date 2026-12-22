package cn.yunjian.notes;

import android.content.*;
import android.database.*;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.*;

/** Only uses the system folder grant. The remote is never the target of file operations. */
final class Mirror {
    static final String AUTH="com.android.externalstorage.documents";
    static final String DIR=Document.MIME_TYPE_DIR;
    final Context c;
    final ContentResolver files;
    final SharedPreferences p;
    final AtomicBoolean stopped;
    final File temp;
    final SQLiteDatabase records;
    final HashSet<String> seen=new HashSet<>();
    final List<String> problems=new ArrayList<>();
    int updated,same,conflicts,skipped;
    String prefix;
    Mirror(Context c,AtomicBoolean stopped) {
        this.c=c;this.stopped=stopped;files=c.getContentResolver();p=Cloud.data(c);
        temp=new File(c.getCacheDir(),"incoming");
        records=c.openOrCreateDatabase("history.db",0,null);
        records.execSQL("CREATE TABLE IF NOT EXISTS files (path TEXT PRIMARY KEY, version TEXT, hash TEXT)");
    }
    static boolean valid(String name){
        if(name.isEmpty()||name.startsWith(".")||name.endsWith(".")||name.endsWith(" "))return false;
        for(char ch:name.toCharArray())if(Character.isISOControl(ch)||"/\\:*?\"<>|".indexOf(ch)>=0)return false;
        return true;
    }
    static String label(ContentResolver cr,Uri uri)throws IOException{
        try(Cursor cur=cr.query(uri,new String[]{Document.COLUMN_DISPLAY_NAME},null,null,null)){
            if(cur!=null&&cur.moveToFirst())return cur.getString(0);
        }
        throw new Cloud.Failure("storage");
    }
    static void release(Context c,String tree){
        if(tree.isEmpty())return;
        try{c.getContentResolver().releasePersistableUriPermission(Uri.parse(tree),3);}catch(Exception ignored){}
    }
    static void bind(Context c,Uri tree,String id,String name,String cloudPath)throws Exception{
        if(id.isEmpty()||!valid(name))throw new Cloud.Failure("partial");
        if(!AUTH.equals(tree.getAuthority())||!DocumentsContract.isTreeUri(tree))throw new Cloud.Failure("local");
        String parent=DocumentsContract.getTreeDocumentId(tree);
        if(!parent.startsWith("primary:")||parent.equals("primary:"))throw new Cloud.Failure("local");
        ContentResolver cr=c.getContentResolver();
        SharedPreferences p=Cloud.data(c);
        String old=p.getString("tree","");
        cr.takePersistableUriPermission(tree,3);
        try{
            Uri base=DocumentsContract.buildDocumentUriUsingTree(tree,parent);
            Uri dst=null;
            if(old.equals(tree.toString())&&p.getString("id","").equals(id)&&p.contains("dest")){
                Uri existing=Uri.parse(p.getString("dest",""));
                try{label(cr,existing);dst=existing;}catch(Exception ignored){}
            }
            if(dst==null)dst=DocumentsContract.createDocument(cr,base,DIR,name);
            if(dst==null)throw new Cloud.Failure("storage");
            String relative=DocumentsContract.getDocumentId(dst).substring("primary:".length());
            if(!p.edit().putString("id",id).putString("name",name).putString("tree",tree.toString()).putString("dest",dst.toString())
                .putString("cloudPath",cloudPath).putString("relative",relative).putBoolean("auto",true).remove("result").remove("details").remove("last")
                .remove("lastOK").remove("counts").remove("repick").remove("reselect").commit())throw new Cloud.Failure("storage");
        }catch(Exception e){if(!old.equals(tree.toString()))release(c,tree.toString());throw e;}
        if(!old.equals(tree.toString()))release(c,old);
    }
    static final class Local {
        final Uri uri;
        final boolean folder;
        final long size;
        Local(Uri uri,boolean folder,long size){this.uri=uri;this.folder=folder;this.size=size;}
    }
    Map<String,Local> children(Uri dir)throws IOException{
        Uri q=DocumentsContract.buildChildDocumentsUriUsingTree(dir,DocumentsContract.getDocumentId(dir));
        HashMap<String,Local> map=new HashMap<>();
        try(Cursor cur=files.query(q,new String[]{Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_SIZE},null,null,null)){
            if(cur==null)throw new IOException();
            while(cur.moveToNext()){
                String key=cur.getString(1).toLowerCase(Locale.ROOT);
                map.put(key,new Local(DocumentsContract.buildDocumentUriUsingTree(dir,cur.getString(0)),DIR.equals(cur.getString(2)),cur.getLong(3)));
            }
        }
        return map;
    }
    private void check()throws Cloud.Failure{
        if(stopped.get())throw new Cloud.Failure("cancel");
    }
    private String digest(InputStream stream,OutputStream out)throws Exception{
        if(stream==null)throw new IOException();
        try(InputStream in=stream){
            byte[] b=new byte[65536];int n;
            MessageDigest md=MessageDigest.getInstance("SHA-256");
            while((n=in.read(b))!=-1){
                check();
                md.update(b,0,n);
                if(out!=null)out.write(b,0,n);
            }
            return android.util.Base64.encodeToString(md.digest(),android.util.Base64.NO_WRAP);
        }
    }
    private String sum(Uri u)throws Exception{return digest(files.openInputStream(u),null);}
    private void note(String path,boolean conflict){
        if(conflict)conflicts++;else skipped++;
        if(problems.size()<25)problems.add(path);
    }
    private String unique(String suffix){return "yj-"+UUID.randomUUID().toString()+suffix;}
    private Uri renamed(Uri from,String to)throws Exception {
        Uri dst=DocumentsContract.renameDocument(files,from,to);
        if(dst==null)throw new IOException();
        return dst;
    }
    private void removeStage(Uri stage){
        if(stage==null)return;
        try{DocumentsContract.deleteDocument(files,stage);}catch(Exception ignored){}
    }
    // Stage and verify the incoming file before moving the original. Never remove a user's untracked file.
    private String install(Uri dir,String name,Local old,String expected)throws Exception{
        Uri stage=DocumentsContract.createDocument(files,dir,"application/octet-stream",unique(".tmp"));
        if(stage==null)throw new IOException();
        Uri backup=null;
        try{
            String hash;
            try(OutputStream out=files.openOutputStream(stage,"w")){
                if(out==null)throw new IOException();
                hash=digest(new FileInputStream(temp),out);
            }
            if(!sum(stage).equals(hash))throw new IOException();
            if(old!=null){
                if(!sum(old.uri).equals(expected))return null;
                if(hash.equals(expected))return hash;
                backup=renamed(old.uri,unique(".bak"));
            }
            try{
                if(backup!=null&&!sum(backup).equals(expected))return null;
                check();
                Uri target=renamed(stage,name);
                stage=target;
                if(!name.equals(label(files,target)))throw new IOException();
                stage=null;
                if(backup!=null){removeStage(backup);backup=null;}
                return hash;
            }finally{
                if(backup!=null){
                    removeStage(stage);stage=null;
                    renamed(backup,name);
                }
            }
        }finally{removeStage(stage);}
    }
    private void file(Uri dir,String rel,String n,JSONObject item,Local old)throws Exception{
        String v=item.optString("version"),key=prefix+rel,prev="",hash="";
        long bytes=item.optLong("size",-1);
        if(bytes<0){note(rel,false);return;}
        try(Cursor row=records.rawQuery("SELECT version,hash FROM files WHERE path=?",new String[]{key})){
            if(row.moveToFirst()){prev=row.getString(0);hash=row.getString(1);}
        }
        if(old!=null){
            if(old.folder||hash.isEmpty()){note(rel,true);return;}
            if(!v.isEmpty()&&v.equals(prev)&&bytes==old.size){same++;return;}
            if(!sum(old.uri).equals(hash)){note(rel,true);return;}
        }
        try{
            Cloud.call(c,"get","ID",item.getString("id"),"Size",bytes);
            if(!temp.isFile()||temp.length()!=bytes)throw new Cloud.Failure("partial");
            check();
            String h=install(dir,n,old,hash);
            if(h==null){note(rel,true);return;}
            records.execSQL("INSERT OR REPLACE INTO files VALUES(?,?,?)",new Object[]{key,v,h});
            updated++;
        }finally{temp.delete();}
    }
    private void walk(String id,Uri dir,String base)throws Exception{
        check();
        if(id.isEmpty()||!seen.add(id))throw new Cloud.Failure("partial");
        JSONObject response=Cloud.call(c,"list","ID",id);
        JSONArray items=response.getJSONArray("items");
        skipped+=response.optInt("skipped");
        Map<String,Local> local=children(dir);
        Set<String> unique=new HashSet<>();
        for(int i=0;i<items.length();i++){
            check();
            JSONObject item=items.optJSONObject(i);
            if(item==null){skipped++;continue;}
            String n=item.optString("name"),child=item.optString("id"),rel=base+n;
            String k=n.toLowerCase(Locale.ROOT);
            if(!valid(n)||child.isEmpty()||!unique.add(k)){note(rel,false);continue;}
            Local old=local.get(k);
            if(item.optBoolean("dir")){
                if(old!=null&&!old.folder){note(rel,true);continue;}
                Uri target;
                if(old==null)target=DocumentsContract.createDocument(files,dir,DIR,n);
                else target=old.uri;
                if(target==null||!label(files,target).equals(n)){note(rel,false);continue;}
                walk(child,target,rel+"/");
            }else{
                try{file(dir,rel,n,item,old);}
                catch(Cloud.Failure e){if(!e.code.equals("partial"))throw e;note(rel,false);}
                Engine.progress=updated+same+conflicts+skipped;
            }
        }
    }
    String sync()throws Exception{
        try{
            String id=p.getString("id",""),dest=p.getString("dest","");
            if(id.isEmpty()||dest.isEmpty())throw new Cloud.Failure("storage");
            prefix=id+"\n"+dest+"\n";
            Uri root=Uri.parse(dest);label(files,root);
            Cloud.connect(c);
            walk(id,root,"");
            if(conflicts+skipped>0)return "issues";
            return "ok";
        }finally{
            records.close();
            temp.delete();
            p.edit().putString("counts","更新 "+updated+"    未变化 "+same+"    冲突 "+conflicts+"    跳过 "+skipped)
               .putString("details",String.join("\n",problems)).apply();
            try{Cloud.call(c,"close");}catch(Exception ignored){}
        }
    }
}
