package io.lan.batterylink;
import java.util.*;
import java.time.*;

// The phone's local wall clock defines reporting slots. Slow wakeups skip missed slots.
final class Plan {
    static final int MAX=200;
    final int day,night,fast,slow;
    Plan(int day,int night,int fast,int slow){
        this.day=day;this.night=night;this.fast=fast;this.slow=slow;
    }
    static String clock(int minute){return String.format(Locale.ROOT,"%02d:%02d",minute/60,minute%60);}
    static int delta(int time,int start){return Math.floorMod(time-start,1440);}
    int dayMinutes(){return delta(night,day);}
    int count(){
        if(fast<1||slow<1)return Integer.MAX_VALUE;
        int a=dayMinutes();
        return (a+fast-1)/fast+(1440-a+slow-1)/slow;
    }
    boolean valid(){return day!=night&&fast>=1&&slow>=1&&fast<=60&&slow<=60&&count()<=MAX;}
    int interactive(){return Math.min(36,220-count());}
    boolean daytime(int m){return delta(m,day)<dayMinutes();}
    int remaining(int m){
        boolean am=daytime(m);
        int step=am?fast:slow;
        return Math.min(delta(am?night:day,m),step-delta(m,am?day:night)%step);
    }
    long next(long now){
        ZonedDateTime t=Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault());
        int m=t.getHour()*60+t.getMinute();
        return t.withSecond(0).withNano(0).plusMinutes(remaining(m)).toInstant().toEpochMilli();
    }
    String summary(){
        return clock(day)+" – "+clock(night)+"    每 "+fast+" 分钟\n"+clock(night)+" – "+clock(day)+"    每 "+slow+" 分钟";
    }
}
