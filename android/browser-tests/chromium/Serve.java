/** Menyalakan server tiruan sendirian, buat tes di Chromium. Mencetak alamatnya, mati waktu stdin ditutup. */
public class Serve { public static void main(String[] a) throws Exception { var t = new id.paimon.core.FakeServer(5, false); System.out.println(t.getAlamat()); System.in.read(); for (var c : t.getCatatan()) System.out.println("CATAT " + c); t.close(); System.exit(0); } }
