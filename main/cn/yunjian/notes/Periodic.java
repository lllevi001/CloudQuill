package cn.yunjian.notes;
import android.app.job.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class Periodic extends JobService {
    private AtomicBoolean token;
    @Override public boolean onStartJob(JobParameters job){
        if(!Cloud.data(this).getBoolean("auto",false))return false;
        AtomicBoolean current=new AtomicBoolean();
        token=current;
        return Engine.start(this,current,()->{
            if(!current.get())jobFinished(job,false);
        });
    }
    @Override public boolean onStopJob(JobParameters params){
        if(token!=null)token.set(true);
        return false;
    }
}
