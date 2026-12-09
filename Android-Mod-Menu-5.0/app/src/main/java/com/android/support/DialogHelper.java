package com.android.support;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Button;
import android.widget.Toast;

public class DialogHelper {

    /**
     * يعرض نافذة فيها زر رابط (اختياري) وزر إغلاق يتفعّل بعد sec ثانية.
     * ملاحظة Java 7: أي متغير يُستخدم داخل كلاس داخلي لازم يكون final.
     */
    public static void showDialogWithLink(final Context context, String title, String message,
                                          String LinkBtnTitle, final String CloseBtnTitle, int sec, final String url) {

        AlertDialog.Builder builder = new AlertDialog.Builder(context)
            .setTitle(title)
            .setMessage(message);

        if (url != null) {
            builder.setPositiveButton(LinkBtnTitle, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        openUrlSafely(context, url);
                    }
                });
        }

        final AlertDialog dialog = builder.create();

        String closeInitTitle = CloseBtnTitle;
        if (sec > 0) {
            closeInitTitle = closeInitTitle + "(" + sec + ")";
        }

        dialog.setButton(DialogInterface.BUTTON_NEGATIVE, closeInitTitle,
            new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                }
            });

        dialog.show();

        // عدّاد تنازلي لزر الإغلاق
        if (sec > 0) {
            final Button closeBtn = dialog.getButton(DialogInterface.BUTTON_NEGATIVE);
            closeBtn.setEnabled(false);

            // المصفوفة تسمح بتغيير القيمة داخل الكلاس الداخلي (لأن int العادي لا يصير final ويتغير)
            final int[] secLeft = { sec };
            final Handler handler = new Handler(Looper.getMainLooper());

            handler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (!dialog.isShowing()) {
                            return; // النافذة انقفلت، نوقف العدّاد
                        }
                        secLeft[0]--;
                        if (secLeft[0] > 0) {
                            closeBtn.setText(CloseBtnTitle + "(" + secLeft[0] + ")");
                            handler.postDelayed(this, 1000);
                        } else {
                            closeBtn.setText(CloseBtnTitle);
                            closeBtn.setEnabled(true);
                        }
                    }
                }, 1000);
        }
    }

    private static void openUrlSafely(Context context, String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(context, "Cannot open link", Toast.LENGTH_SHORT).show();
        }
    }
}

