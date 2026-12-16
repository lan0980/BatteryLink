package io.lan.batterylink;

import android.app.*;
import static io.lan.batterylink.Glass.*;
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
    ScheduleDialog(Main activity){a=activity;}
    NumberPicker wheel(LinearLayout row,String label,int max,int initial){
        LinearLayout group=a.box(row,0,0,0,false);a.weight(group,1,0);
        a.txt(group,label,14,MUTED,true,0).setGravity(Gravity.CENTER);
        NumberPicker wheel=new NumberPicker(a);wheel.setContentDescription(label);
        wheel.setMinValue(0);wheel.setMaxValue(max);
        wheel.setFormatter(n->n<10?"0"+n:Integer.toString(n));
        wheel.setValue(initial);
        if(android.os.Build.VERSION.SDK_INT>=29)wheel.setTextColor(INK);
        group.setGravity(Gravity.CENTER_HORIZONTAL);group.addView(wheel,-2,-2);
        return wheel;
    }
    void time(boolean isDay){
        int start=isDay?day:night;
        LinearLayout content=Glass.body(a);
        LinearLayout row=a.box(content,0,0,12,true);row.setBackground(Glass.tint(a,!isDay));
        NumberPicker hours=wheel(row,"小时",23,start/60);
        TextView separator=a.txt(row,"∶",23,TEAL,true,0);
        separator.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        NumberPicker minutes=wheel(row,"分钟",59,start%60);
        a.txt(content,"按本机时间，使用 24 小时制。",14,MUTED,false,12);
        Glass.show(Glass.dialog(a,Symbol.CLOCK,isDay?"白天开始时间":"夜间开始时间",content)
            .setNegativeButton("取消",null).setPositiveButton("确定",(d,i)->{
                hours.clearFocus();minutes.clearFocus();
                int value=hours.getValue()*60+minutes.getValue();
                if(isDay)day=value;else night=value;
                update();
            }).create());
    }
    EditText interval(LinearLayout root,boolean daylight,int value){
        LinearLayout tile=a.box(root,0,10,12,false);
        tile.setBackground(Glass.tint(a,!daylight));
        TextView label=a.txt(tile,"",15,INK,true,0);
        if(daylight)dayLabel=label;else nightLabel=label;
        LinearLayout row=a.box(tile,0,5,0,true);
        Button b=a.button(row,"",false,()->time(daylight));
        if(daylight)dayTime=b;else nightTime=b;
        a.weight(b,1.2f,0);b.setMaxLines(1);
        b.setAutoSizeTextTypeUniformWithConfiguration(12,17,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        EditText edit=new EditText(a);edit.setInputType(InputType.TYPE_CLASS_NUMBER);
        edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2)});
        Glass.field(edit,true);edit.setSingleLine();edit.setGravity(Gravity.CENTER);
        edit.setText(String.valueOf(value));edit.setSelectAllOnFocus(true);
        edit.setContentDescription(daylight?"白天间隔分钟":"夜间间隔分钟");
        a.add(row,edit,0);a.weight(edit,.57f,6);
        TextView unit=a.txt(row,"分钟",14,MUTED,false,0);
        unit.setPadding(a.dp(6),0,0,0);unit.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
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
        preview.setTextColor(s.valid()?TEAL:WARN);
        preview.setText(day==night?"两个开始时间须不同":
            s.fast<1||s.fast>60||s.slow<1||s.slow>60?"请输入 1 到 60 分钟":
            !s.valid()?"每天约 "+s.count()+" 条，超过 200 条。请延长间隔。":
            "每天计划 "+s.count()+" 条  ·  另外最多 "+s.interactive()+" 次互动");
        dialog.getButton(-1).setEnabled(s.valid());
    }
    void show(){
        Plan s=Devices.plan(a.p);day=s.day;night=s.night;
        LinearLayout content=Glass.body(a);
        a.txt(content,"点左侧调整开始时间，右侧填写间隔。按本机时间运行。",14,MUTED,false,0);
        dayStep=interval(content,true,s.fast);nightStep=interval(content,false,s.slow);
        preview=a.txt(content,"",16,INK,true,16);
        a.txt(content,"低电量与插拔电源优先上报。计划最多 200 条，给临时刷新和提醒留出额度。",14,MUTED,false,8);
        instant=new CheckBox(a);instant.setText("开启详细共享时响应远程刷新");Glass.choice(instant);
        instant.setChecked(a.p.getBoolean("instant",true));a.add(content,instant,14);
        a.txt(content,"取消勾选可减少后台连接。对方仍能收到定时上报和低电量提醒。",14,MUTED,false,4);
        a.button(content,"恢复默认",false,()->{
            day=420;night=1380;dayStep.setText("15");nightStep.setText("60");instant.setChecked(true);update();
        });
        dialog=Glass.dialog(a,Symbol.CLOCK,"本机发送计划",content)
            .setNegativeButton("取消",null).setPositiveButton("保存",null).create();
        Glass.show(dialog);update();
        dialog.getButton(-1).setOnClickListener(v->{
            Plan next=plan();if(!next.valid())return;
            a.p.edit().putInt("dayStart",day).putInt("nightStart",night).putInt("dayStep",next.fast)
                .putInt("nightStep",next.slow).putBoolean("instant",instant.isChecked())
                .putLong("nextSlot",next.next(System.currentTimeMillis())).apply();
            dialog.dismiss();a.restart();a.toast("已保存本机发送计划");
        });
    }
}
