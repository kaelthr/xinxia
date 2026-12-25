package com.kaelthr.xinxia.sim;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Person;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

public class SimActivity extends Activity {
    private static final String CHANNEL = "sim_chat";
    private static final int WECHAT_ID = 1001;
    private static final int QQ_ID = 1002;
    private static final int QQ_SUMMARY_ID = 1003;

    private final List<Msg> wechat = new ArrayList<>();
    private final List<Msg> qq = new ArrayList<>();
    private NotificationManager nm;

    private static class Msg {
        String sender;
        String text;
        long time;
        Msg(String sender, String text, long time) {
            this.sender = sender;
            this.text = text;
            this.time = time;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        NotificationChannel channel = new NotificationChannel(CHANNEL, "模拟聊天消息",
                NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("模拟微信/QQ 的群消息通知");
        nm.createNotificationChannel(channel);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (18 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);

        TextView title = new TextView(this);
        title.setText("模拟微信 / QQ 通知");
        title.setTextSize(22);
        root.addView(title);

        TextView hint = new TextView(this);
        hint.setText("仅用于测试信匣。每次发送都会更新同一会话通知；旧消息时间戳保持不变，用于验证拆条和去重。");
        hint.setTextSize(13);
        hint.setPadding(0, pad / 2, 0, pad);
        root.addView(hint);

        addButton(root, "微信式：发一组 3 条", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                long now = System.currentTimeMillis();
                wechat.add(new Msg("张三", "明天下午三点开会", now - 2000));
                wechat.add(new Msg("李四", "收到", now - 1000));
                wechat.add(new Msg("王五", "我晚点确认", now));
                postWechat();
            }
        });
        addButton(root, "微信式：追加 1 条", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                wechat.add(new Msg("张三", "记得带上合同", System.currentTimeMillis()));
                postWechat();
            }
        });
        addButton(root, "QQ式：发一组 2 条", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                long now = System.currentTimeMillis();
                qq.add(new Msg("老同学", "周六聚餐几点？", now - 1000));
                qq.add(new Msg("我", "六点吧", now));
                postQq();
            }
        });
        addButton(root, "QQ式：追加 1 条", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                qq.add(new Msg("老同学", "好，老地方见", System.currentTimeMillis()));
                postQq();
            }
        });
        addButton(root, "QQ式：只发摘要通知", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Notification n = new Notification.Builder(SimActivity.this, CHANNEL)
                        .setSmallIcon(android.R.drawable.ic_dialog_info)
                        .setContentTitle("模拟QQ群")
                        .setContentText("[2条] 张三：明天开会；李四：收到")
                        .setAutoCancel(true)
                        .build();
                nm.notify("qq_summary", QQ_SUMMARY_ID, n);
            }
        });
        addButton(root, "清空模拟通知", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                wechat.clear();
                qq.clear();
                nm.cancelAll();
            }
        });
        setContentView(scroll);
    }

    private void addButton(LinearLayout root, String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextSize(15);
        b.setOnClickListener(listener);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = (int) (10 * getResources().getDisplayMetrics().density);
        root.addView(b, lp);
    }

    private void postWechat() {
        postConversation("模拟微信群", "sim_wechat", WECHAT_ID, wechat);
    }

    private void postQq() {
        postConversation("模拟QQ群", "sim_qq", QQ_ID, qq);
    }

    private void postConversation(String title, String tag, int id, List<Msg> messages) {
        if (messages.isEmpty()) {
            return;
        }
        Person me = new Person.Builder().setName("我").build();
        Notification.MessagingStyle style = new Notification.MessagingStyle(me);
        style.setConversationTitle(title);
        for (Msg m : messages) {
            style.addMessage(m.text, m.time, new Person.Builder().setName(m.sender).build());
        }
        Msg last = messages.get(messages.size() - 1);
        Notification n = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(last.sender + "：" + last.text)
                .setStyle(style)
                .setAutoCancel(true)
                .setOnlyAlertOnce(false)
                .build();
        nm.notify(tag, id, n);
    }
}
