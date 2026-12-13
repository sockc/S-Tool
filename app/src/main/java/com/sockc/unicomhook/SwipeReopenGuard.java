package com.sockc.unicomhook;

import android.app.usage.UsageEvents;
import android.app.usage.UsageEventsQuery;
import android.os.Build;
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
            long end=System.currentTimeMillis()+1;
            FreezeRuntimeStats.hit(FreezeRuntimeStats.Event.SWIPE_REOPEN_QUERY);
            UsageEvents events;
            if(Build.VERSION.SDK_INT>=35){
                UsageEventsQuery query=new UsageEventsQuery.Builder(wall,end).setPackageNames(pkg)
                        .setEventTypes(UsageEvents.Event.ACTIVITY_RESUMED).build();
                events=manager.queryEvents(query);
            }else events=manager.queryEvents(wall,end);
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
