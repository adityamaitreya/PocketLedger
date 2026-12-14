package in.pocket.logbook;
import android.service.notification.*;
import android.app.Notification;
import android.os.Bundle;
public class Alerts extends NotificationListenerService{
 static final String[] apps={"com.google.android.apps.nbu.paisa.user","com.phonepe.app","net.one97.paytm","com.msf.kbank.mobile","com.kotak811mobilebankingapp.instantsavingsupiscanandpayrecharge"};
 public void onNotificationPosted(StatusBarNotification n){
  String pkg=n.getPackageName();
  if(!java.util.Arrays.asList(apps).contains(pkg)||!getSharedPreferences("settings",0).getBoolean(pkg,false))return;
  Notification a=n.getNotification();
  if((a.flags&Notification.FLAG_GROUP_SUMMARY)!=0)return;
  Bundle b=a.extras;
  CharSequence body=b.getCharSequence(Notification.EXTRA_BIG_TEXT);
  if(body==null)body=b.getCharSequence(Notification.EXTRA_TEXT,"");
  Ledger.capture(this,b.getCharSequence(Notification.EXTRA_TITLE,"")+" "+body,pkg,n.getKey()+":"+n.getPostTime(),n.getPostTime());
 }
}
