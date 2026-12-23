import id.paimon.core.*
import kotlinx.serialization.json.*
import kotlin.test.*

/** Menjalankan `shared/cases/reducer.json`, kasus yang sama dengan `cases.test.mjs` di web. */
class ReducerTest {
    private val kasus = json.parseToJsonElement(javaClass.getResource("/reducer.json")!!.readText()).jsonArray.map { it.jsonObject }

    @Test fun `kasus bersama`() {
        assertTrue(kasus.size >= 10)
        for (k in kasus) {
            val nama = k["nama"]!!.jsonPrimitive.content; val t = TurnHidup("t1"); val h = k["harap"]!!.jsonObject
            val baris = k["baris"]!!.jsonArray.mapIndexed { i, b -> Baris(i + 1L, 1000L + i * 100, "t1", "a", "local", "c", b.jsonArray[0].jsonPrimitive.content, b.jsonArray[1].jsonObject) }
            baris.forEach(t::ambil)
            if (k["ulang"] != null) baris.forEach { assertFalse(t.ambil(it), nama) }
            val b = t.bacaan()
            assertEquals(h["jawaban"]!!.jsonPrimitive.content, t.jawaban, nama); assertEquals(h["keadaan"]!!.jsonPrimitive.content, t.keadaan.name.lowercase(), nama)
            assertEquals(h["sampingan"] != null, t.sampingan, nama)
            h["langkah"]?.let { l -> assertEquals(l.jsonArray.map { x -> x.jsonArray.map { it.jsonPrimitive.content } }, b.langkah.map { listOfNotNull(it.teks, it.keadaan.name.lowercase(), it.rinci) }, nama) }
            if ("izin" in h) assertEquals(h["izin"]!!.jsonPrimitive.contentOrNull, b.tungguIzin, nama)
            h["artifact"]?.let { l -> assertEquals(l.jsonArray.map { x -> x.jsonArray.map { it.jsonPrimitive.content } }, b.artifact.map { listOf(it.id, it.path) }, nama) }
        }
    }
    @Test fun `alamat artifact`() {
        val a = artifactDari("/artifacts/nova/artifacts/menu%20baru/index.html")!!
        assertEquals("artifacts/menu baru/index.html", a.path); assertEquals("nova:menu baru", a.id); assertEquals("menu baru", a.nama)
        assertNull(artifactDari("/automations/x")); assertEquals("nova:artifacts/satu.html", HalamanArtifact("nova", "artifacts/satu.html").id)
    }
    @Test fun `alamat polos ditolak kecuali mesin sendiri`() {
        assertNull(alamatAman("http://vps.contoh.test")); assertNull(alamatAman("bukan alamat")); assertNotNull(alamatAman("https://vps.contoh.test/")); assertNotNull(alamatAman("http://127.0.0.1:4180"))
    }
    @Test fun `izin menunjukkan perintahnya utuh`() {
        assertEquals("rm x", izinDari(IzinKawat("1", "exec", preview = PratinjauKawat("command", command = "rm x"))).isi)
        val u = izinDari(IzinKawat("1", "edit", reason = "biar rapi", preview = PratinjauKawat("edit", path = "a", hunk = listOf(PotonganKawat("-", "b"), PotonganKawat("+", "c")))))
        assertEquals("- b\n+ c\n\nbiar rapi", u.isi); assertEquals("Mau mengubah a", u.judul); assertFalse(izinDari(IzinKawat("1", "x", grantable = false)).bisaSeterusnya)
    }
    @Test fun `tabel dengan koma dan kutipan`() = assertEquals(listOf(listOf("item", "total"), listOf("Soto, ayam", "17"), listOf("6\" pipa", "")), bacaCsv("item,total\r\n\"Soto, ayam\",17\n\"6\"\" pipa\",\n"))
    @Test fun `id proyek baru`() {
        assertEquals("warung-mbok-sri", Workspace.idBaru("Warung Mbok Sri!", emptySet())); assertEquals("warung-2", Workspace.idBaru("Warung", setOf("warung"))); assertEquals("proyek", Workspace.idBaru("한국어", emptySet())); assertEquals("a-proyek", Workspace.idBaru("A", emptySet()))
    }
}
