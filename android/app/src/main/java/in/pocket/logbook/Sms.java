package in.pocket.logbook;
import android.content.*;
import android.provider.Telephony.Sms.Intents;
import android.telephony.SmsMessage;
public class Sms extends BroadcastReceiver{
 public void onReceive(Context c,Intent i){
  if(!Intents.SMS_RECEIVED_ACTION.equals(i.getAction()))return;
  String id=c.getSharedPreferences("settings",0).getString("sender","");

  SmsMessage[] parts=Intents.getMessagesFromIntent(i);
  if(parts==null||parts.length==0)return;
  if(parts[0]==null)return;
  String origin=parts[0].getOriginatingAddress();
  String source="SMS";
  if(!Rules.accepts(id,origin)){
   try(Ledger ledger=new Ledger(c)){
    String bank=BankProfiles.resolve(ledger.getReadableDatabase(),origin);
    if(bank==null)return;
    source=bank+" · SMS";
   }
  }
  for(SmsMessage p:parts)if(p==null||!origin.equalsIgnoreCase(p.getOriginatingAddress()))return;
  StringBuilder b=new StringBuilder();
  for(SmsMessage p:parts)b.append(p.getMessageBody());
  Ledger.capture(c,b.toString(),source,("SMS".equals(source)?"sms:":"sms:"+origin+":")+parts[0].getTimestampMillis(),parts[0].getTimestampMillis());
 }
}
