/** Runs the fake server on its own, for tests in Chromium. Prints its address, and stops when stdin closes. */
public class Serve { public static void main(String[] a) throws Exception { var t = new id.paimon.core.FakeServer(5, false); System.out.println(t.getBaseUrl()); System.in.read(); for (var c : t.getRequests()) System.out.println("CATAT " + c); t.close(); System.exit(0); } }
