package cn.yunjian.notes;

import android.app.*;
import android.content.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.text.*;
import android.text.method.PasswordTransformationMethod;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

public final class Home extends Activity {
    static final int BG=0xfff6f7fd, TEXT=0xff19213f, MUTED=0xff586580, BRAND=0xff5546ce, LIGHT=0xffebe9ff, BORDER=0xffe3e5f1, WHITE=0xffffffff, WARN=0xffb04228;
    static final int F=-1,W=-2;
    int px(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    SharedPreferences p;
    ScrollView scroll;
    LinearLayout page;
    TextView alert,live;
    boolean busy,watch,refresh,choosing,small;
    String pendingId="",pendingName="",pendingPath="",stage="";
    private ArrayList<String> folderIds=new ArrayList<>(),folderNames=new ArrayList<>();
    private android.window.OnBackInvokedCallback folderBack;
    private int operation;
    private long lastRendered;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        p=Cloud.data(this);
        if(state!=null){
            pendingId=state.getString("id","");pendingName=state.getString("vault","");
            pendingPath=state.getString("cloudPath","");
        }
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        scroll=new ScrollView(this);
        scroll.setBackgroundColor(BG);scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        FrameLayout viewport=new FrameLayout(this);
        viewport.setBackgroundColor(BG);
        viewport.addView(scroll,F,F);
        if(Build.VERSION.SDK_INT>=30)viewport.setOnApplyWindowInsetsListener((v,in)->{
            android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            v.setPadding(i.left,i.top,i.right,i.bottom);
            if(in.isVisible(WindowInsets.Type.ime())){
                scroll.post(()->{
                    View focus=getCurrentFocus();
                    if(focus instanceof EditText){
                        Rect bounds=new Rect();focus.getDrawingRect(bounds);
                        scroll.offsetDescendantRectToMyCoords(focus,bounds);
                        int target=Math.max(0,Math.min(bounds.top-px(18),bounds.bottom+px(150)-scroll.getHeight()));
                        scroll.scrollTo(0,target);
                    }
                });
            }
            return WindowInsets.CONSUMED;
        });
        setContentView(viewport);
        if(state!=null&&state.containsKey("folderIds")&&p.contains("box")&&!p.getBoolean("expired",false)){
            folderIds=state.getStringArrayList("folderIds");
            folderNames=state.getStringArrayList("folderNames");
            loadFolders(true);
        }else route();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        super.onSaveInstanceState(state);state.putString("id",pendingId);state.putString("vault",pendingName);
        state.putString("cloudPath",pendingPath);
        if(choosing){
            state.putStringArrayList("folderIds",new ArrayList<>(folderIds));
            state.putStringArrayList("folderNames",new ArrayList<>(folderNames));
        }
    }
    @Override protected void onResume(){
        super.onResume();
        if(Engine.eligible(p)&&p.getBoolean("auto",false) &&
            getSystemService(android.app.job.JobScheduler.class).getPendingJob(Engine.JOB)==null)Engine.schedule(this);
        Engine.main.removeCallbacks(tick);Engine.main.post(tick);
    }
    @Override protected void onPause(){Engine.main.removeCallbacks(tick);super.onPause();}
    @Override protected void onDestroy(){operation++;super.onDestroy();}
    private final Runnable tick=new Runnable(){
        public void run(){
            if(watch&&!busy){
                String now=p.getString("result","");
                if(refresh!=Engine.running||!now.equals(stage)||lastRendered!=p.getLong("last",0))dashboard();
                if(Engine.running&&live!=null)live.setText("正在同步，已检查 "+Engine.progress+" 个文件");
            }
            Engine.main.postDelayed(this,650);
        }
    };
    void route(){
        if(!p.contains("box")||p.getBoolean("expired",false)){login();return;}
        if(canReturnToSync())dashboard();else browseDrive();
    }
    @Override public void onBackPressed(){
        if(busy){toast("正在处理，请稍候");return;}
        if(choosing&&!folderIds.isEmpty()){parentFolder();return;}
        if(choosing&&canReturnToSync()){dashboard();return;}
        if(!watch&&(stage.equals("code")||stage.equals("phone")||stage.equals("sms"))){cancelLogin();return;}
        super.onBackPressed();
    }
    LinearLayout column(){LinearLayout a=new LinearLayout(this);a.setOrientation(LinearLayout.VERTICAL);return a;}
    LinearLayout row(){LinearLayout a=new LinearLayout(this);a.setGravity(Gravity.CENTER_VERTICAL);return a;}
    TextView text(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);
        t.setLineSpacing(px(2),1);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));
        t.setIncludeFontPadding(false);return t;
    }
    GradientDrawable shape(int fill,int r,int stroke){
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(px(r));
        if(stroke!=0)d.setStroke(px(1),stroke);return d;
    }
    void buttonStyle(View v,int fill,int r,int line,Runnable action){
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x305a53c4),shape(fill,r,line),shape(WHITE,r,0)));
        v.setFocusable(true);v.setOnClickListener(view->{if(!busy)action.run();});
    }
    void add(View v,int gap){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(F,W);lp.topMargin=px(gap);page.addView(v,lp);}
    void centered(String s,int size,int color,int top,boolean bold){
        TextView t=text(s,size,color,bold);t.setGravity(Gravity.CENTER);add(t,top);
    }
    TextView action(String s,Runnable task){
        TextView t=text(s,15,BRAND,false);t.setGravity(Gravity.CENTER);t.setPadding(px(9),0,px(9),0);t.setMinHeight(px(46));buttonStyle(t,0,12,0,task);return t;
    }
    void primary(String label,Runnable task){
        TextView t=action(label,task);t.setTextSize(17);t.setTextColor(WHITE);
        t.setTypeface(Typeface.DEFAULT_BOLD);t.setMinHeight(px(56));buttonStyle(t,BRAND,16,0,task);add(t,18);
    }
    void showError(String message){
        if(alert==null){toast(message);return;}
        alert.setText(message);alert.setVisibility(View.VISIBLE);
    }
    void makeAlert(){
        alert=text("",14,WARN,false);alert.setGravity(Gravity.CENTER);alert.setVisibility(View.GONE);
        alert.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);add(alert,12);
    }
    void toast(String message){Toast.makeText(this,message,Toast.LENGTH_LONG).show();}
    void start(String title,String right,Runnable fn,boolean confidential){
        if(Build.VERSION.SDK_INT>=33&&folderBack!=null){
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(folderBack);
            folderBack=null;
        }
        watch=false;choosing=false;stage="";live=null;alert=null;
        if(!Transport.TEST&&confidential)getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        small=getResources().getConfiguration().screenHeightDp<700;
        scroll.removeAllViews();page=column();
        page.setPadding(px(22),px(6),px(22),px(26));
        FrameLayout outer=new FrameLayout(this);
        int width=Math.min(getResources().getDisplayMetrics().widthPixels,px(524));
        outer.addView(page,new FrameLayout.LayoutParams(width,W,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
        scroll.addView(outer,new ScrollView.LayoutParams(F,W));
        LinearLayout header=row();ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.book);
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);icon.setScaleX(1.55f);icon.setScaleY(1.55f);
        header.addView(icon,px(33),px(34));
        TextView head=text(title,18,TEXT,true);head.setPadding(px(7),0,0,0);header.addView(head,new LinearLayout.LayoutParams(0,W,1));
        if(!right.isEmpty())header.addView(action(right,fn));
        header.setMinimumHeight(px(50));add(header,0);
        header.setDefaultFocusHighlightEnabled(false);header.setFocusableInTouchMode(true);header.requestFocus();scroll.scrollTo(0,0);
        if(Transport.TEST)centered("离线测试版  ·  仅使用虚构数据",12,WARN,1,false);
    }
    void art(int height){
        if(small)height=Math.round(height*.70f);
        page.addView(new Artwork(this),F,px(height));
    }
    void dialog(String title,String message){
        new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("知道了",null).show();
    }
    void help(){
        dialog("登录与同步说明","云笺是独立的第三方工具，与 Apple 无隶属关系。\n\n通过 rclone 连接中国大陆 iCloud。需要 Apple 账户主密码和双重认证，不能使用 App 专用密码。密码和验证码不写入文件。会话用 Android 密钥库加密保存，可能具备访问其他 iCloud 数据的权限。请仅在信任本应用时登录。\n\n应用只下载所选文件夹及其子目录中的文件，跳过以点开头的文件和文件夹。手机端的编辑不会上传，云端删除或改名后旧副本会保留。退出登录后会清除本机会话，保留手机上的文件。\n\n云笺 0.1.1  ·  ARM64");
    }
    void hideInput(){
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(scroll.getWindowToken(),0);
    }
    interface Work {JSONObject run()throws Exception;}
    interface Next {void accept(JSONObject result)throws Exception;}
    void execute(Work task,Next ok,Runnable onFail){
        if(busy)return;
        hideInput();busy=true;
        int seq=++operation;
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(true);page.addView(bar,1,new LinearLayout.LayoutParams(F,px(5)));
        if(alert!=null)alert.setVisibility(View.GONE);
        Engine.worker.execute(()->{
            JSONObject result=null;Exception error=null;
            try{result=task.run();}catch(Exception e){error=e;}
            JSONObject value=result;Exception fail=error;
            Engine.main.post(()->{
                if(seq!=operation||isDestroyed())return;
                busy=false;page.removeView(bar);
                try{if(fail!=null)throw fail;ok.accept(value);}
                catch(Exception e){
                    String code=Cloud.reason(e);
                    if(onFail!=null)onFail.run();
                    if(code.equals("expired")||code.equals("key")){
                        p.edit().putBoolean("expired",true).apply();Engine.schedule(this);login();
                    }
                    showError(Cloud.message(code));
                }
            });
        });
    }
    EditText field(LinearLayout group,String icon,String hint,int type){
        LinearLayout line=row();line.setPadding(px(4),0,px(6),0);
        line.addView(new Mark(this,icon,MUTED),px(46),px(56));
        EditText input=new EditText(this);
        input.setSingleLine(true);input.setInputType(type);input.setTextSize(16);input.setTextColor(TEXT);
        if(icon.equals("lock")||icon.equals("shield")) input.setTransformationMethod(PasswordTransformationMethod.getInstance());
        input.setHint(hint);input.setHintTextColor(0xff737c93);input.setBackground(null);
        input.setPadding(px(2),px(17),0,px(17));input.setMinHeight(px(60));input.setSaveEnabled(false);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        input.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_NEXT);
        line.addView(input,new LinearLayout.LayoutParams(0,W,1));
        if(icon.equals("lock")){
            Mark eye=new Mark(this,"off",MUTED);input.setTag(eye);eye.setContentDescription("显示密码");
            buttonStyle(eye,0,20,0,()->{
                if(!(input.getTransformationMethod() instanceof PasswordTransformationMethod)){
                    input.setTransformationMethod(PasswordTransformationMethod.getInstance());eye.kind="off";eye.setContentDescription("显示密码");
                }else{input.setTransformationMethod(null);eye.kind="eye";eye.setContentDescription("隐藏密码");}
                input.setSelection(input.length());eye.invalidate();
            });
            line.addView(eye,px(46),px(48));
        }
        group.addView(line,F,W);return input;
    }
    void divide(LinearLayout group,int left){
        View line=new View(this);line.setBackgroundColor(BORDER);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(F,px(1));lp.leftMargin=px(left);group.addView(line,lp);
    }
    LinearLayout panel(int top){
        LinearLayout g=column();g.setBackground(shape(WHITE,18,BORDER));g.setPadding(px(1),px(1),px(1),px(1));add(g,top);return g;
    }
    void done(EditText field,Runnable fn){
        field.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_ACTION_DONE);
        field.setOnEditorActionListener((v,i,e)->{if(i==EditorInfo.IME_ACTION_DONE){if(!busy)fn.run();return true;}return false;});
    }
    void login(){
        start("云笺","使用说明",this::help,true);
        art(180);
        centered("连接国区 iCloud",27,TEXT,9,true);
        centered("将 iCloud 云盘文件单向同步到手机",15,MUTED,9,false);
        LinearLayout group=panel(26);
        EditText account=field(group,"profile","Apple 账户邮箱或手机号",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        divide(group,50);
        EditText pass=field(group,"lock","Apple 账户密码",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        account.setId(View.generateViewId());pass.setId(View.generateViewId());
        account.setNextFocusDownId(pass.getId());account.setNextFocusForwardId(pass.getId());
        account.setOnEditorActionListener((v,id,event)->{
            if(id==EditorInfo.IME_ACTION_NEXT){pass.requestFocus();return true;}
            return false;
        });
        makeAlert();
        Runnable submit=()->{
            String user=account.getText().toString().trim();
            if(user.isEmpty()||pass.length()==0){hideInput();showError("请填写 Apple 账户和密码。");return;}
            if(!android.util.Patterns.EMAIL_ADDRESS.matcher(user).matches() && !user.matches("[+]?[0-9][0-9 -]{5,18}")){
                hideInput();showError("请使用有效的 Apple 账户邮箱或手机号。");return;
            }
            String secret=pass.getText().toString();pass.setText("");
            if(pass.getTransformationMethod()==null){
                pass.setTransformationMethod(PasswordTransformationMethod.getInstance());
                Mark eye=(Mark)pass.getTag();
                eye.kind="off";eye.setContentDescription("显示密码");eye.invalidate();
            }
            execute(()->signIn("login","Account",user,"Password",secret),this::afterLogin,null);
        };
        primary("登录并继续",submit);done(pass,submit);
        LinearLayout safe=row();safe.setGravity(Gravity.TOP);
        safe.addView(new Mark(this,"shield",BRAND),px(32),px(23));
        TextView security=text("第三方应用通过 rclone 登录。密码不保存，登录会话加密保存在本机。仅在信任本应用时继续。",13,MUTED,false);
        security.setLineSpacing(px(5),1);security.setPadding(px(4),0,px(4),0);safe.addView(security,new LinearLayout.LayoutParams(0,W,1));add(safe,21);
        if(p.getBoolean("expired",false)){
            showError("登录已过期，手机上的文件已保留。");add(action("清除本机会话",this::logout),12);
        }
    }
    JSONObject signIn(String op,Object... data)throws Exception{
        JSONObject out=Cloud.call(getApplicationContext(),op,data);
        if(out.has("session")){
            p.edit().putBoolean("reselect",true).commit();
            Cloud.save(getApplicationContext(),out.getJSONObject("session"));
        }
        return out;
    }
    void cancelLogin(){
        Engine.worker.execute(()->Cloud.reset(getApplicationContext(),false));login();
    }
    void afterLogin(JSONObject r)throws Exception{
        if(r.has("session")){browseDrive();return;}
        start("云笺","返回登录",this::cancelLogin,true);stage=r.getString("stage");
        art(145);centered("双重认证",26,TEXT,12,true);
        if(stage.equals("phone")){
            centered("选择接收验证码的号码",15,MUTED,12,false);makeAlert();
            JSONArray numbers=r.getJSONArray("phones");
            for(int i=0;i<numbers.length();i++){
                JSONObject num=numbers.getJSONObject(i);
                add(action(num.optString("text"),()->verify(num.optString("value"))),10);
            }
            return;
        }
        String hint="请输入受信任 Apple 设备上显示的验证码";
        if(stage.equals("sms"))hint="请输入短信中的验证码";
        centered(hint,15,MUTED,12,false);
        EditText code=field(panel(24),"shield","6 位验证码",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        makeAlert();
        Runnable send=()->{if(code.length()!=6){showError("请输入完整的 6 位验证码。");return;}
            String value=code.getText().toString();code.setText("");verify(value);};
        primary("验证并选择文件夹",send);done(code,send);
        if(stage.equals("code"))add(action("改用短信验证",()->verify("sms")),10);
    }
    void verify(String answer){
        if(answer.isEmpty())return;
        execute(()->signIn("verify","Answer",answer),this::afterLogin,this::login);
    }
    void item(LinearLayout group,String mark,String label,String value,Runnable onTap,View end){
        LinearLayout line=row();line.setMinimumHeight(px(60));line.setPadding(px(8),px(9),px(9),px(9));
        line.addView(new Mark(this,mark,BRAND),px(39),px(38));
        LinearLayout info=column();info.setPadding(px(4),0,px(4),0);
        info.addView(text(label,16,TEXT,false));
        if(!value.isEmpty()){TextView sub=text(value,13,MUTED,false);sub.setPadding(0,px(5),0,0);info.addView(sub);}
        line.addView(info,new LinearLayout.LayoutParams(0,W,1));
        if(end!=null)line.addView(end);
        if(onTap!=null){
            buttonStyle(line,0,16,0,onTap);
            if(end==null)line.addView(new Mark(this,"next",MUTED),px(32),px(38));
        }
        group.addView(line,F,W);
    }
    boolean canReturnToSync(){
        return p.contains("dest")&&!p.getBoolean("reselect",false);
    }
    void browseDrive(){
        if(Engine.running){toast("请等待本次同步结束。");return;}
        folderIds.clear();folderNames.clear();
        loadFolders(true);
    }
    void parentFolder(){
        int last=folderIds.size()-1;
        folderIds.remove(last);folderNames.remove(last);
        loadFolders(false);
    }
    String currentPath(){
        if(folderNames.isEmpty())return "iCloud 云盘";
        return "iCloud 云盘 / "+String.join(" / ",folderNames);
    }
    String currentFolderId(){
        if(folderIds.isEmpty())return "";
        return folderIds.get(folderIds.size()-1);
    }
    void loadFolders(boolean reconnect){
        start("云笺","退出登录",this::logout,false);choosing=true;
        if(Build.VERSION.SDK_INT>=33&&(!folderIds.isEmpty()||canReturnToSync())){
            folderBack=this::onBackPressed;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,folderBack);
        }
        add(text("选择同步文件夹",25,TEXT,true),25);
        add(text(currentPath(),15,MUTED,false),12);
        makeAlert();
        String parent=currentFolderId();
        execute(()->Cloud.folders(getApplicationContext(),parent,reconnect),
            r->picker(r.optJSONArray("items")),()->picker(null));
    }
    void picker(JSONArray folders){
        if(!folderIds.isEmpty()){
            String id=currentFolderId(),name=folderNames.get(folderNames.size()-1);
            if(folders!=null){
                if(Mirror.valid(name))primary("同步此文件夹",()->choose(id,name,currentPath()));
                else showError("手机不支持此文件夹名称，请选择其他文件夹。");
            }
            add(action("返回上一级",this::parentFolder),6);
        }
        if(folders!=null){
            LinearLayout group=null;
            for(int i=0;i<folders.length();i++){
                JSONObject a=folders.optJSONObject(i);if(a==null)continue;
                String id=a.optString("id"),name=a.optString("name");
                if(group==null)group=panel(14);else divide(group,52);
                if(a.isNull("name")||name.isEmpty()){
                    item(group,"folder","未命名文件夹","名称不可用",null,null);continue;
                }
                if(a.isNull("id")||id.isEmpty()||folderIds.contains(id)){
                    item(group,"folder",name,"无法打开此文件夹",null,null);continue;
                }
                item(group,"folder",name,"",()->{
                    folderIds.add(id);folderNames.add(name);loadFolders(false);
                },null);
            }
            if(group==null){
                String empty="没有子文件夹。";
                if(folderIds.isEmpty())empty="iCloud 云盘中暂无可选文件夹。";
                centered(empty,14,MUTED,20,false);
            }
        }
        add(action("重新读取",()->loadFolders(true)),16);
        if(canReturnToSync())add(action("返回同步主页",this::dashboard),4);
    }
    void choose(String id,String name,String path){
        if(Engine.running){toast("同步进行中，请稍后再试。");return;}
        if(id.isEmpty()||!Mirror.valid(name)){showError("请重新选择云端文件夹。");return;}
        pendingId=id;pendingName=name;pendingPath=path;
        if(id.equals(p.getString("id",""))&&p.contains("dest")&&!p.getBoolean("repick",false)&&choosing){
            p.edit().putString("name",name).putString("cloudPath",path).remove("reselect").remove("result").putBoolean("auto",true).apply();
            Engine.schedule(this);dashboard();autoFirst();return;
        }
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION|
            Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        i.putExtra(DocumentsContract.EXTRA_INITIAL_URI,DocumentsContract.buildDocumentUri(Mirror.AUTH,"primary:Documents"));
        try{startActivityForResult(i,118);}
        catch(ActivityNotFoundException e){showError("请启用系统文件选择器后重试。");}
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code!=118)return;
        if(result!=RESULT_OK||data==null||data.getData()==null){showError("已取消文件夹授权，未更改同步位置。");return;}
        if(Engine.running||pendingId.isEmpty()){toast("请重新选择云端文件夹");return;}
        String id=pendingId,name=pendingName,path=pendingPath;Uri tree=data.getData();
        busy=true;
        Engine.worker.execute(()->{
            try{
                Mirror.bind(getApplicationContext(),tree,id,name,path);
                Engine.main.post(()->{
                    Engine.schedule(getApplicationContext());
                    if(!isDestroyed()){busy=false;dashboard();autoFirst();}
                });
            }catch(Exception e){Engine.main.post(()->{if(!isDestroyed()){busy=false;showError(Cloud.message(Cloud.reason(e)));}});}
        });
    }
    void autoFirst(){
        if(Engine.metered(this)){p.edit().putString("result","wait").apply();dashboard();return;}
        runManual();
    }
    void runManual(){
        if(Engine.running){Engine.stop();toast("将在当前文件处理结束后停止。");return;}
        if(!Engine.eligible(p)){route();return;}
        try{startForegroundService(new Intent(this,ManualService.class));}
        catch(RuntimeException e){toast("无法启动同步，请保持应用在前台后重试。");}
    }
    void confirmTransfer(){
        if(Engine.running||!Engine.metered(this)){runManual();return;}
        new AlertDialog.Builder(this).setTitle("使用当前网络？").setMessage("当前网络按流量计费，本次同步可能下载较大的文件。")
            .setPositiveButton("继续同步",(d,i)->runManual()).setNegativeButton("取消",null).show();
    }
    void toggle(LinearLayout group,String mark,String title,String key){
        Switch sw=new Switch(this);sw.setChecked(p.getBoolean(key,true));sw.setContentDescription(title);sw.setMinHeight(px(40));
        sw.setOnCheckedChangeListener((v,b)->{
            p.edit().putBoolean(key,b).apply();
            if(!Engine.schedule(this))toast(Cloud.message("schedule"));
            dashboard();
        });
        item(group,mark,title,"",sw::toggle,sw);
    }
    String interval(int m){if(m==15)return "每 15 分钟";if(m==360)return "每 6 小时";return "每小时";}
    void intervalPicker(){
        String[] items={interval(15),interval(60),interval(360)};
        int[] mins={15,60,360};int selected=1;
        for(int i=0;i<mins.length;i++)if(p.getInt("minutes",60)==mins[i])selected=i;
        new AlertDialog.Builder(this).setTitle("后台检查频率").setSingleChoiceItems(items,selected,(d,i)->{
            p.edit().putInt("minutes",mins[i]).apply();d.dismiss();Engine.schedule(this);dashboard();
        }).show();
    }
    String date(long t){return new SimpleDateFormat("MM月dd日 HH:mm",Locale.CHINA).format(new Date(t));}
    void dashboard(){
        start("云笺","使用说明",this::help,false);
        watch=true;refresh=Engine.running;stage=p.getString("result","");lastRendered=p.getLong("last",0);
        String name=p.getString("name",""),folder=p.getString("relative","");
        // Older bindings stored only the name of a direct child of Obsidian.
        String cloudPath=p.getString("cloudPath","iCloud 云盘 / Obsidian / "+name);
        art(109);centered(name,25,TEXT,6,true);
        String status="准备同步";
        int color=MUTED;
        if(refresh){status="正在同步，已检查 "+Engine.progress+" 个文件";color=BRAND;}
        else if(stage.equals("ok")){status="同步完成  ·  "+date(p.getLong("lastOK",0));color=0xff177663;}
        else if(!stage.isEmpty()){status=Cloud.message(stage);color=WARN;}
        live=text(status,14,color,false);live.setGravity(Gravity.CENTER);add(live,9);
        if(p.contains("counts")&&!refresh)centered(p.getString("counts",""),13,MUTED,7,false);
        makeAlert();
        if(p.getBoolean("expired",false)){
            primary("重新登录",this::login);
        }else if(p.getBoolean("repick",false)){
            primary("授权手机文件夹",()->choose(p.getString("id",""),name,cloudPath));
        }else{
            String title="立即同步";if(refresh)title="停止本次同步";
            primary(title,this::confirmTransfer);
        }
        if(!p.getString("details","").isEmpty())add(action("查看未更新的文件",()->dialog("保留本地文件，最多显示 25 项",p.getString("details",""))),4);
        LinearLayout location=panel(16);
        item(location,"folder","云端目录",cloudPath,null,null);
        divide(location,51);
        item(location,"folder","手机目录",folder,()->dialog("查看本地文件","在文件管理器中打开内部存储中的\\n\\n"+folder+"\\n\\n手机上的修改不会上传。"),null);
        if(Engine.eligible(p)){
        LinearLayout sync=panel(12);
        toggle(sync,"ok","自动同步","auto");
        if(p.getBoolean("auto",true)){
            divide(sync,51);toggle(sync,"wifi","仅在非计费网络下自动同步","wifi");
            divide(sync,51);
            TextView freq=text(interval(p.getInt("minutes",60))+"  › ",15,BRAND,false);
            item(sync,"time","检查频率","",this::intervalPicker,freq);
        }
        }else{
            centered("自动同步已暂停",14,WARN,14,false);
        }
        centered("仅从 iCloud 下载，手机上的改动不会上传。",13,MUTED,14,false);
        LinearLayout foot=row();
        if(Engine.eligible(p))foot.addView(action("切换文件夹",this::browseDrive),new LinearLayout.LayoutParams(0,W,1));
        foot.addView(action("退出登录",this::logout),new LinearLayout.LayoutParams(0,W,1));
        add(foot,5);
    }
    void logout(){
        if(Engine.running){toast("请先停止本次同步。");return;}
        new AlertDialog.Builder(this).setTitle("退出登录？").setMessage("将关闭定时同步并清除本机登录会话。已下载的文件会保留。")
            .setPositiveButton("退出登录",(d,i)->{
                if(Engine.running){toast("请先停止本次同步。");return;}
                String grant=p.getString("tree","");
                p.edit().clear().apply();Engine.schedule(this);
                Engine.worker.execute(()->{
                    Cloud.reset(getApplicationContext(),true);
                    getApplicationContext().deleteDatabase("history.db");
                    Mirror.release(getApplicationContext(),grant);
                });
                folderIds.clear();folderNames.clear();pendingId="";pendingName="";pendingPath="";login();
            }).setNegativeButton("取消",null).show();
    }
}
