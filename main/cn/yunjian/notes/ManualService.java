package cn.yunjian.notes;
import android.app.*;
import android.content.Intent;
import android.os.IBinder;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ManualService extends Service {
    private AtomicBoolean current;
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        String channel="transfer";
        NotificationManager manager=getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(channel,"同步进度",NotificationManager.IMPORTANCE_LOW));
        PendingIntent pi=PendingIntent.getActivity(this,1,new Intent(this,Home.class),PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(this,channel).setSmallIcon(R.drawable.sync)
            .setContentTitle("正在同步文件").setContentText("从 iCloud 下载到手机")
            .setContentIntent(pi).setOngoing(true).setProgress(0,0,true).build();
        startForeground(118,n);
        if(current!=null)return START_NOT_STICKY;
        current=new AtomicBoolean();
        if(!Engine.start(this,current,this::finish))finish();
        return START_NOT_STICKY;
    }
    private void finish(){current=null;stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
    @Override public void onTimeout(int startId,int type){if(current!=null)current.set(true);finish();}
    @Override public IBinder onBind(Intent i){return null;}
}
