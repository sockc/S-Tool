package com.sockc.unicomhook;

public final class SwipeProbePolicyTest {
    private static int n;
    private static void check(boolean ok){if(!ok)throw new AssertionError("swipe probe case "+(n+1));n++;}
    public static void main(String[] args){
        SwipeProbePolicy.Evidence e=SwipeProbePolicy.parse("I/wm_task_removed: [123,remove-task]\nI/am_remove_task( 123): [456]\nI/wm_task_created: [789]\nI/am_create_task: [2,3]\n");
        check(e.removed==2&&e.created==2);check(e.lines.size()==4);check(e.hasRemoval());check(!e.authorizedToFreeze());
        e=SwipeProbePolicy.parse("I/wm_task_removed_extra: [2]\nI/other: wm_task_removed: [2]\nwm_task_removed:\n");
        check(e.removed==0&&!e.hasRemoval());check(e.lines.isEmpty());check(!e.authorizedToFreeze());
        e=SwipeProbePolicy.parse(null);check(e.lines.isEmpty());check(!e.authorizedToFreeze());
        e=SwipeProbePolicy.parse("wm_task_removed: [12,remove-task]\r\nwm_task_removed: [12,finish-activity]\r\n");
        check(e.removed==2);check(!e.authorizedToFreeze());
        StringBuilder many=new StringBuilder();for(int i=0;i<200;i++)many.append("I/wm_task_removed: [").append(i).append("]\n");
        e=SwipeProbePolicy.parse(many.toString());check(e.removed==200);check(e.lines.size()==80);check(e.lines.get(0).endsWith("[120]"));check(e.lines.get(79).endsWith("[199]"));
        try{e.lines.clear();throw new AssertionError("mutable evidence");}catch(UnsupportedOperationException ex){n++;}
        e=SwipeProbePolicy.parse("I/wm_task_removed: "+new String(new char[501]).replace('\0','x'));check(e.lines.isEmpty());
        e=SwipeProbePolicy.parse("I/wm_task_removed: [12,\u0000]\n");check(e.lines.isEmpty());
        System.out.println("PASS "+n+" read-only swipe diagnostic parsing and no-mutation cases");
    }
}
