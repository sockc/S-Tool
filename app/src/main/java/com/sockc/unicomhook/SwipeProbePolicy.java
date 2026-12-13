package com.sockc.unicomhook;

import java.util.*;
import java.util.regex.*;

/** Read-only event evidence. An event tag or a removed task ID alone is never a swipe proof. */
final class SwipeProbePolicy {
    static final int MAX_LINES=80;
    private static final Pattern LINE=Pattern.compile("^\\s*(?:[0-9]+(?:\\.[0-9]+)?\\s+)?(?:[0-9]+\\s+){0,2}(?:[VDIWEF]\\s+)?(wm_task_removed|am_remove_task|wm_task_created|am_create_task)\\s*:\\s*(.{1,500})$");
    private SwipeProbePolicy(){}
    static final class Evidence {
        final List<String> lines;
        final int removed,created;
        Evidence(List<String> lines,int removed,int created){
            this.lines=Collections.unmodifiableList(new ArrayList<>(lines));this.removed=removed;this.created=created;
        }
        boolean hasRemoval(){return removed>0;}
        boolean authorizedToFreeze(){return false;} // Diagnostic evidence never authorizes mutation.
    }
    static Evidence parse(String output){
        List<String> out=new ArrayList<>();int removed=0,created=0;
        if(output==null)return new Evidence(out,0,0);
        for(String line:output.split("\\r?\\n")){
            Matcher m=LINE.matcher(line);
            if(!m.matches())continue;
            String tag=m.group(1),payload=m.group(2);
            if(payload.indexOf('\u0000')>=0)continue;
            if(tag.endsWith("_removed")||"am_remove_task".equals(tag))removed++;else created++;
            if(out.size()==MAX_LINES)out.remove(0);
            out.add(tag+": "+payload);
        }
        return new Evidence(out,removed,created);
    }
}
