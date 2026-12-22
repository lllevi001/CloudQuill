package cn.yunjian.notes;

import android.app.job.*;
import android.content.*;
import android.net.*;
import android.os.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class Engine {
    static final int JOB=2406;
    static final ExecutorService worker=Executors.newSingleThreadExecutor();
    static final Handler main=new Handler(Looper.getMainLooper());
    static volatile boolean running;
    static volatile int progress;
    static AtomicBoolean cancel;
    static boolean eligible(SharedPreferences d){
        return !d.getBoolean("reselect",false)&&d.contains("box")&&d.contains("dest")&&!d.getBoolean("expired",false)&&!d.getBoolean("repick",false);
    }
    static boolean schedule(Context c){
        SharedPreferences d=Cloud.data(c);
        JobScheduler js=c.getSystemService(JobScheduler.class);
        if(!eligible(d)||!d.getBoolean("auto",false)){
            js.cancel(JOB);return true;
        }
        int net=JobInfo.NETWORK_TYPE_ANY;
        if(d.getBoolean("wifi",true))net=JobInfo.NETWORK_TYPE_UNMETERED;
        long interval=d.getInt("minutes",60)*60000L;
        try{
            JobInfo job=new JobInfo.Builder(JOB,new ComponentName(c,Periodic.class))
                .setRequiredNetworkType(net).setPeriodic(interval).setPersisted(true).build();
            if(js.schedule(job)==JobScheduler.RESULT_SUCCESS)return true;
        }catch(RuntimeException ignored){}
        js.cancel(JOB);
        d.edit().putBoolean("auto",false).putString("result","schedule").apply();
        return false;
    }
    static boolean metered(Context c) {
        return Cloud.data(c).getBoolean("wifi",true)&&c.getSystemService(ConnectivityManager.class).isActiveNetworkMetered();
    }
    static void stop(){if(cancel!=null)cancel.set(true);}
    static boolean start(Context app,AtomicBoolean token,Runnable done){
        Context c=app.getApplicationContext();
        SharedPreferences d=Cloud.data(c);
        if(running||!eligible(d))return false;
        running=true;progress=0;cancel=token;
        d.edit().putString("result","busy").remove("counts").remove("details").apply();
        worker.execute(()->{
            String result;
            try{result=new Mirror(c,token).sync();}
            catch(Exception e){result=Cloud.reason(e);}
            String status=result;
            main.post(()->{
                SharedPreferences.Editor ed=d.edit().putString("result",status).putLong("last",System.currentTimeMillis());
                if(status.equals("expired")||status.equals("key"))ed.putBoolean("expired",true);
                if(status.equals("storage"))ed.putBoolean("repick",true);
                if(status.equals("ok"))ed.putLong("lastOK",System.currentTimeMillis());
                ed.apply();
                cancel=null;running=false;
                if(!eligible(d))schedule(c);
                done.run();
            });
        });
        return true;
    }
}
