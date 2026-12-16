package io.lan.batterylink;

import android.app.*;
import android.content.*;
import android.text.*;
import android.view.*;
import android.widget.*;

final class ScheduleDialog {
    final Main a;
    int day,night;
    EditText dayStep,nightStep;
    Button dayTime,nightTime;
    TextView preview,dayLabel,nightLabel;
    CheckBox instant;
    AlertDialog dialog;
    static final int INK=0xff14344b,MUTED=0xff395367;
    ScheduleDialog(Main activity){a=activity;}
    void time(boolean isDay){
        int start=isDay?day:night;
        new TimePickerDialog(a,(v,h,m)->{
            if(isDay)day=h*60+m;else night=h*60+m;
            update();
        },start/60,start%60,true).show();
    }
    EditText interval(LinearLayout root,boolean daylight,int value){
        LinearLayout tile=a.box(root,0,10,12,false);
        tile.setBackground(Frost.panel(a.dp(17),a.dp(1),0xfff6fbff,daylight?0xffdef6ec:0xffe4edfb));
        TextView label=a.txt(tile,"",15,INK,true,0);
        if(daylight)dayLabel=label;else nightLabel=label;
        LinearLayout row=a.box(tile,0,5,0,true);
        Button b=a.button(row,"",false,()->time(daylight));
        if(daylight)dayTime=b;else nightTime=b;
        a.weight(b,1.2f,0);
        EditText edit=new EditText(a);edit.setInputType(InputType.TYPE_CLASS_NUMBER);
        edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});
        edit.setTextColor(INK);edit.setSingleLine();edit.setGravity(Gravity.CENTER);
        edit.setText(String.valueOf(value));edit.setSelectAllOnFocus(true);
        edit.setContentDescription(daylight?"白天间隔分钟":"夜间间隔分钟");
        a.add(row,edit,0);a.weight(edit,.57f,6);
        TextView unit=a.txt(row,"分钟",14,MUTED,false,0);
        unit.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        edit.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){if(dialog!=null)update();}
        });
        return edit;
    }
    int value(EditText field){try{return Integer.parseInt(field.getText().toString());}catch(Exception invalid){return 0;}}
    Plan plan(){return new Plan(day,night,value(dayStep),value(nightStep));}
    void update(){
        Plan s=plan();
        dayLabel.setText("白天  ·  至 "+Plan.clock(night));
        nightLabel.setText("夜间  ·  至 "+Plan.clock(day));
        dayTime.setText(Plan.clock(day));nightTime.setText(Plan.clock(night));
        dayTime.setContentDescription("白天开始时间 "+Plan.clock(day));
        nightTime.setContentDescription("夜间开始时间 "+Plan.clock(night));
        preview.setTextColor(s.valid()?0xff00675b:0xff9c3e16);
        preview.setText(day==night?"两个开始时间须不同":
            s.fast<1||s.fast>60||s.slow<1||s.slow>60?"请输入 1 到 60 分钟":
            !s.valid()?"每天约 "+s.count()+" 条，超过 200 条。请延长间隔。":
            "每天计划 "+s.count()+" 条  ·  另外最多 "+s.interactive()+" 次互动");
        dialog.getButton(-1).setEnabled(s.valid());
    }
    void show(){
        Plan s=Devices.plan(a.p);day=s.day;night=s.night;
        ScrollView scroll=new ScrollView(a);
        LinearLayout content=new LinearLayout(a);content.setOrientation(1);scroll.addView(content);
        content.setPadding(a.dp(20),a.dp(12),a.dp(20),a.dp(12));
        a.txt(content,"点左侧调整开始时间，右侧填写间隔。按本机时间运行。",14,MUTED,false,0);
        dayStep=interval(content,true,s.fast);nightStep=interval(content,false,s.slow);
        preview=a.txt(content,"",16,INK,true,16);
        a.txt(content,"低电量与插拔电源优先上报。计划最多 200 条，给临时刷新和提醒留出额度。",14,MUTED,false,8);
        instant=new CheckBox(a);instant.setText("开启详细共享时响应远程刷新");instant.setTextColor(INK);
        instant.setChecked(a.p.getBoolean("instant",true));a.add(content,instant,14);
        a.txt(content,"取消勾选可减少后台连接。对方仍能收到定时上报和低电量提醒。",14,MUTED,false,4);
        dialog=new AlertDialog.Builder(a).setTitle("本机发送计划").setView(scroll)
            .setNegativeButton("取消",null).setNeutralButton("恢复默认",null).setPositiveButton("保存",null).create();
        dialog.show();update();
        dialog.getButton(-3).setOnClickListener(v->{
            day=420;night=1380;dayStep.setText("15");nightStep.setText("60");instant.setChecked(true);update();
        });
        dialog.getButton(-1).setOnClickListener(v->{
            Plan next=plan();if(!next.valid())return;
            a.p.edit().putInt("dayStart",day).putInt("nightStart",night).putInt("dayStep",next.fast)
                .putInt("nightStep",next.slow).putBoolean("instant",instant.isChecked())
                .putLong("nextSlot",next.next(System.currentTimeMillis())).apply();
            dialog.dismiss();a.restart();a.toast("已保存本机发送计划");
        });
    }
}
