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
  long dec15=java.time.Instant.parse("2026-12-14T20:52:00Z").toEpochMilli();
  Rules debit=Rules.parseSms("Rs.25.00 debited from Kotak811 a/c XX0076. If this payment fails, amount will be refunded in 3-5 days -Kotak",dec15);
  assert debit!=null && debit.amount==2500 && debit.ref.isEmpty() && debit.merchant.isEmpty() && debit.bankDate==null;
  assert Rules.parseSms("Rs.1,250.50 debited from Kotak Bank a/c XX0076. If this payment fails, amount will be refunded in 3-5 days -Kotak",dec15).amount==125050;
  assert Rules.parseSms("Rs.25.00 credited to Kotak811 a/c XX0076. If this payment fails, amount will be refunded in 3-5 days -Kotak",dec15)==null;
  Rules sent=Rules.parseSms("Sent Rs.1.00 from XX0076 to Aryan  Patel on 13-Dec-26. UPI ref no. 123456789016. Not you? Tap https://kotk.in/KOTAKD/JoiurI to report -Kotak",dec15);
  assert sent!=null && sent.amount==100 && sent.merchant.equals("Aryan Patel") && sent.ref.equals("123456789016") && sent.bankDate.equals("2026-12-13");
  Rules sentAc=Rules.parseSms("Sent Rs.1.00 from Kotak Bank A/c X0076 to JYOTI  SHARMA on 13-12-26. UPI Ref 123456789011. Not done by you? Tap https://kotak.bank.in/KBANKT/Fraud",dec15);
  assert sentAc!=null && sentAc.amount==100 && sentAc.merchant.equals("JYOTI SHARMA") && sentAc.ref.equals("123456789011") && sentAc.bankDate.equals("2026-12-13");
  assert Rules.parseSms("Received Rs.35.00 from VAIBHAV  SHARMA in your Kotak811 a/c XX0076 on 15-Dec-26. UPI ref no. 123456789058. View balance: https://kotk.in/KOTAKD/JpzHcQ -Kotak",dec15).incoming;
  assert Rules.parseSms("DO NOT SHARE OTP WITH ANYONE!123470 is the OTP for txn of INR 165.00 at PAYTM using Kotak Bank Card 0058  (valid for 3 mins).",dec15)==null;
  assert java.util.Arrays.asList(Alerts.apps).contains("com.kotak811mobilebankingapp.instantsavingsupiscanandpayrecharge");
  credits(dec15);
  System.out.println("Rule tests passed");
 }
 // {message, amount in paise, payer, reference}
 static void credits(long time){
  String[][] in={
   {"Received Rs.35.00 from VAIBHAV  SHARMA in your Kotak811 a/c XX0076 on 15-Dec-26. UPI ref no. 123456789058. View balance: https://kotk.in/KOTAKD/JpzHcQ -Kotak","3500","VAIBHAV SHARMA","123456789058"},
   {"Received Rs.1,380.00 in your Kotak Bank AC X0076 from MOHIT SAINI on 16-12-26.UPI Ref:123456789641","138000","MOHIT SAINI","123456789641"},
   {"Received Rs.10.00 in your Kotak Bank AC X0076 from mohit.s-1@okaxis on 16-12-26.UPI Ref:123456789642","1000","mohit.s-1@okaxis","123456789642"},
   {"Received Rs. 50 on 16-12-26 in your Kotak Bank A/C X0076 by an A/C linked to mobile X0000 IMPS Ref no 123456789643","5000","","123456789643"},
   {"Transaction of Rs.25.00 to Mr MOHIT  SAINI has failed. Refund has been credited to your Kotak811 a/c XX0076-Kotak","2500","Refund",""},
   {"Rs. 25 is credited to Kotak Bank A/C no.  X0076 for reversal of UPI transaction Ref no  123456789644","2500","Refund","123456789644"},
   {"Refund Alert! INR 199.00 credited to your SuperCard ending with 0000 from MEESHO TECHNOLOGIES PRI - Utkarsh SFBL","19900","MEESHO TECHNOLOGIES PRI",""},
   {"VAIBHAV SHARMA paid you ₹35.00 Paid via Google Pay","3500","VAIBHAV SHARMA",""},
   {"Google Pay Vaibhav Sharma paid you ₹35","3500","Vaibhav Sharma",""},
   {"Vaibhav Sharma sent you ₹35","3500","Vaibhav Sharma",""},
   {"Vaibhav Sharma sent ₹35 to you","3500","Vaibhav Sharma",""},
   {"Money received ₹35.00 sent by Vaibhav Sharma","3500","Vaibhav Sharma",""},
   {"Received Rs.35.00 from Vaibhav Sharma. Sent via UPI","3500","Vaibhav Sharma",""},
   {"You received ₹35 from Vaibhav Sharma","3500","Vaibhav Sharma",""},
   {"₹100 credited","10000","",""}};
  for(String[] c:in){
   Rules r=Rules.parseSms(c[0],time);
   assert r!=null && r.incoming : c[0];
   assert r.amount==Long.parseLong(c[1]) && r.merchant.equals(c[2]) && r.ref.equals(c[3]) : c[0]+" -> "+r.amount+"|"+r.merchant+"|"+r.ref;
   assert Rules.parse(c[0])==null : "also a debit: "+c[0];
  }
  assert Rules.parseSms(in[0][0],time).bankDate.equals("2026-12-15");
  String[] out={"You paid ₹35.00 to Zomato","₹35 paid to Zomato. Payment received by Zomato","Zomato received ₹35 from you. Paid via UPI",
   "Paid ₹999 to YOU Broadband","You sent ₹35 to Vaibhav Sharma","Rs.142.00 spent via Kotak Debit Card XX0000 at PAYTM on 16/12/2026. Avl bal Rs.183.39 Not you?Tap https://kotak.bank.in/KBANKT/Fraud",
   "Sent Rs.1.00 from XX0076 to Aryan  Patel on 13-Dec-26. UPI ref no. 123456789016. Not you? Tap https://kotk.in/KOTAKD/JoiurI to report -Kotak",
   "Rs.25.00 debited from Kotak811 a/c XX0076. If this payment fails, amount will be refunded in 3-5 days -Kotak"};
  for(String s:out){Rules r=Rules.parseSms(s,time);assert r!=null && !r.incoming : s;}
  String[] neither={"We have received payment of INR 500 for your SuperCard ending 0000. Your available limit is now INR 900 -Utkarsh SFBL",
   "Dear Customer, we've received your payment of INR 500 for your SuperCard. Your available limit is now INR 900. Happy spending! - Utkarsh SFBL",
   "Dear Customer, your payment of INR 500 for your SuperCard could not be completed. If your money was deducted, it will be credited back within 9 working days - Utkarsh SFBL",
   "Request received for registering Kotak Bank a/c with Google Pay on 16-12-26 10:10. Not you? Call on 18000000000",
   "123771 is the OTP for txn of INR 142.00 at PAYTM using Kotak Bank Card 0000 (valid for 3 mins).",
   "Vaibhav Sharma sent you a payment request for ₹35","Loan of Rs.50,000 can be credited to your account today","Get up to ₹500 credited to your wallet",
   "DEAR HDFCBANK CARDMEMBER, PAYMENT OF Rs. 500.00 RECEIVED TOWARDS YOUR CREDIT CARD ENDING WITH 0000 ON 16-12-26",
   "HDFC Bank Cardmember, Online Payment of Rs.500.00 vide Ref# 9FC9AF was credited to your card ending 0000 On 16/DEC/26",
   "Rs 500 debited from A/c XX0000 and credited to beneficiary account"};
  for(String s:neither)assert Rules.parseSms(s,time)==null : s;
  assert Rules.nameMatch("Vaibhav","VAIBHAV  SHARMA")==2 && Rules.nameMatch("vaibhav sharma","Mr VAIBHAV  SHARMA")==3;
  assert Rules.nameMatch("Vaibhav bhai","VAIBHAV SHARMA")==1 && Rules.nameMatch("Aryan","VAIBHAV SHARMA")==0 && Rules.nameMatch("","VAIBHAV")==0;
 }
}
