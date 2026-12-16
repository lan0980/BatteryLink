package io.lan.batterylink;

import android.app.job.*;
import android.os.*;

public final class UpdateJob extends JobService {
    private final Handler main=new Handler(Looper.getMainLooper());
    private JobParameters running;
    private Thread task;
    public boolean onStartJob(JobParameters job){
        if(Updates.interval(this)==0)return false;
        task=Updates.start(this,true,()->main.post(()->{
            if(running==job){running=null;task=null;jobFinished(job,false);}
        }));
        if(task==null)return false;
        running=job;
        return true;
    }
    public boolean onStopJob(JobParameters job){
        if(running!=null && running.getJobId()==job.getJobId()){
            running=null;
            if(task!=null)task.interrupt();
            task=null;
        }
        return false;
    }
}
