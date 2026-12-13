package in.pocket.logbook;
class Test{
 public static void main(String[] args){
  assert Rules.accepts("KOTAKB","JM-KOTAKB-S");
  assert Rules.accepts(Rules.KOTAK_SENDER,"JM-KOTAKB-S");
  assert Rules.SENDERS.size()==27;
  for(String sender:Rules.SENDERS)assert Rules.accepts(Rules.KOTAK_SENDER,sender);
  assert !Rules.accepts("KOTAKB","JM");
  assert !Rules.accepts("","JM-KOTAKB-S");
  Rules sms=Rules.parseSms("Sent Rs.60.00 from Kotak Bank AC X0000 to 9000000000@ybl on 17-05-26.UPI Ref 123456789012. Not you, https://kotak.com/KBANKT/Fraud");
  String timed="Sent Rs.60.00 from Kotak Bank AC X0000 to 9000000000@ybl on 17-05-26 at 2:35 PM. UPI Ref 123456789012";
  Rules withTime=Rules.parseSms(timed);
  assert withTime.transactionTime==java.time.Instant.parse("2026-05-17T09:05:00Z").toEpochMilli();
  assert withTime.merchant.equals("9000000000@ybl");
  assert withTime.ref.equals("123456789012");
  assert Rules.parseSms(timed.replace("2:35 PM","12:35 AM")).transactionTime==java.time.Instant.parse("2026-05-16T19:05:00Z").toEpochMilli();
  assert Rules.parseSms(timed.replace("2:35 PM","25:65")).transactionTime==null;
  assert sms.transactionTime==null;
  assert sms.amount==6000 && sms.bankDate.equals("2026-05-17");
  assert sms.merchant.equals("9000000000@ybl") && sms.ref.equals("123456789012");
  assert sms.match("123456789012","",999999,true)==2;
  assert !Rules.accepts("KOTAKB","VM-HDFCBK-S");
  assert !Rules.accepts("KOTAKB","VM-KOTAKBFAKE");
  assert !Rules.accepts("","unknown");
  for(String s:new String[]{"OTP 123456 for Rs.100 spent","Rs.100 debited failed","₹100 credited","₹100 paid pending","Rs 50 debited reversed","Payment request ₹100"})assert Rules.parse(s)==null;
  Rules r=Rules.parse("Rs.1,234.50 debited from Kotak Bank A/c XX123 to Zomato via UPI Ref No 123456789012");
  assert r.amount==123450 && r.merchant.equals("Zomato") && r.ref.equals("123456789012");
  assert r.match(r.ref,"",999999,true)==2;
  assert r.match("123456789013","Zomato",100,true)==0;
  assert r.match("","",100,true)==1;
  Rules n=Rules.parse("You paid ₹1,234.50 to Zomato");
  assert n.match(r.ref,r.merchant,1000,true)==2;
  assert n.match("",r.merchant,1000,false)==1;
  assert n.match("",r.merchant,310000,true)==0;
  String superCard="Dear Customer, your SuperCard 0000 debited for INR 20.00 on 10 Dec 09:43 PM for UPI - 671002426759. To dispute call 18003097986 - Utkarsh SFBL";
  long received=java.time.Instant.parse("2026-12-13T12:00:00Z").toEpochMilli();
  Rules card=Rules.parseSms(superCard,received);
  assert card.amount==2000 && card.ref.equals("671002426759") && card.merchant.isEmpty();
  assert card.bankDate.equals("2026-12-10");
  assert card.transactionTime==java.time.Instant.parse("2026-12-10T16:13:00Z").toEpochMilli();
  assert Rules.parseSms(superCard,java.time.Instant.parse("2027-01-01T10:00:00Z").toEpochMilli()).bankDate.equals("2026-12-10");
  assert Rules.parseSms(superCard.replace("debited","credited"),received)==null;
  System.out.println("Rule tests passed");
 }
}
