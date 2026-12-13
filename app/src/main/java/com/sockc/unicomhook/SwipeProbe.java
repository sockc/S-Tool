package com.sockc.unicomhook;

/** User-requested, bounded snapshot of Android task events. Never clears logs or changes app state. */
final class SwipeProbe {
    private SwipeProbe(){}
    static SwipeProbePolicy.Evidence read()throws Exception{
        return SwipeProbePolicy.parse(FreezeRootStatus.run(
                "/system/bin/logcat -b events -d -t 1000 -v tag wm_task_removed:V am_remove_task:V wm_task_created:V am_create_task:V '*:S'",12));
    }
    static String describe(SwipeProbePolicy.Evidence e){
        StringBuilder out=new StringBuilder("最近事件缓冲区（并非本次操作专属）\n任务移除 "+e.removed+" · 任务创建 "+e.created);
        out.append("\n仅供本机诊断，不据此自动冻结。任务移除不等于用户划卡。");
        if(e.lines.isEmpty())out.append("\n未观察到支持的事件标签；不能认定厂商不支持。");
        else for(String line:e.lines)out.append('\n').append(line);
        return out.toString();
    }
}
