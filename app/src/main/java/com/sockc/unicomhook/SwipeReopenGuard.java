package com.sockc.unicomhook;

import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;

/** Event-triggered query only; absence of permission or usable event data never authorizes a stop. */
final class SwipeReopenGuard {
    private SwipeReopenGuard(){}
    static boolean noResume(Context c,String pkg,long wall){
        try{
            if(!ExitFreezeMonitor.permitted(c)||!SwipeFreezePolicy.fresh(wall,System.currentTimeMillis()))return false;
            UsageStatsManager manager=c.getSystemService(UsageStatsManager.class);
            if(manager==null)return false;
            UsageEvents events=manager.queryEvents(wall,System.currentTimeMillis()+1);
            if(events==null)return false;
            UsageEvents.Event event=new UsageEvents.Event();int count=0;
            while(events.hasNextEvent()){
                if(++count>1024||!events.getNextEvent(event))return false;
                if(pkg.equals(event.getPackageName())&&event.getEventType()==UsageEvents.Event.ACTIVITY_RESUMED)return false;
            }
            return true;
        }catch(Exception e){return false;}
    }
}
