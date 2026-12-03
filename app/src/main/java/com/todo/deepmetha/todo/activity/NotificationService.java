package com.todo.deepmetha.todo.activity;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.todo.deepmetha.todo.R;

/**
 * Created by deepmetha on 8/30/16.
 */
public class NotificationService extends Service {

    private NotificationManager mManager;

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
    }


    @Override
    public void onStart(Intent intent, int startId) {
        super.onStart(intent, startId);
        // Getting Notification Service
        mManager = (NotificationManager) this.getApplicationContext()
                .getSystemService(
                        this.getApplicationContext().NOTIFICATION_SERVICE);
        if (intent != null) {
            Bundle b = intent.getExtras();
            String TaskTitle = b.getString("TaskTitle");
            String TaskPrority = b.getString("TaskPrority");
            int id = b.getInt("id");

            // 1. 通知チャネルの定義 (API 26以上で必要)
            String CHANNEL_ID = "todo_channel_id";
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID,
                        "To Do Remainder Channel",
                        // IMPORTANCE_HIGH にすることで「前面に出る」初期設定になる
                        NotificationManager.IMPORTANCE_HIGH
                );
                channel.setDescription("Task Notifications");
                channel.enableLights(true);
                // ヘッドアップ通知にするためには、バイブレーションの設定もチャネル側で行うのが確実です
                channel.enableVibration(true);
                channel.setVibrationPattern(new long[]{1000, 1000, 1000, 1000, 1000});

                mManager.createNotificationChannel(channel);
            }

            Intent intent1 = new Intent(this.getApplicationContext(), MainActivity.class);
            intent1.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);

            // 2. PendingIntent のフラグ修正 (API 31+ 対策)
            int flags = PendingIntent.FLAG_ONE_SHOT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                flags |= PendingIntent.FLAG_IMMUTABLE; // または用途により MUTABLE
            }

            PendingIntent pendingNotificationIntent = PendingIntent.getActivity(
                    this.getApplicationContext(), id, intent1, flags);

            // 3. NotificationCompat.Builder を使用 (android.app.Notification.Builder ではなく)
            NotificationCompat.Builder builder = new NotificationCompat.Builder(this, CHANNEL_ID);
            builder.setAutoCancel(true)
                    .setContentTitle("To Do Remainder")
                    .setContentText(TaskTitle)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentIntent(pendingNotificationIntent)
                    .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
                    // API 26 未満のデバイスに対してチャネル側で「バイブレーション」「前面に出す」
                    .setVibrate(new long[]{1000, 1000, 1000, 1000, 1000})
                    .setPriority( NotificationCompat.PRIORITY_HIGH)  ;

            // 優先度による色の設定
            if ("Normal".equals(TaskPrority)) {
                builder.setLights(Color.BLUE, 3000, 3000);
            } else if ("Low".equals(TaskPrority)) {
                builder.setLights(Color.GREEN, 3000, 3000);
            } else {
                builder.setLights(Color.RED, 3000, 3000);
            }

            builder.setSubText("Priority: " + TaskPrority);

            // 通知の表示 (Android 13+ では POST_NOTIFICATIONS 権限が必要)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                    || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                    == PackageManager.PERMISSION_GRANTED) {
                mManager.notify(id, builder.build());
            }
        }
    }

    @Override
    public void onDestroy() {
        // TODO Auto-generated method stub
        super.onDestroy();
    }
}
