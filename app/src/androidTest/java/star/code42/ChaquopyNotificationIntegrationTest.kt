package star.code42

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ChaquopyNotificationIntegrationTest {

    @Test
    fun processamentoExecutaInterpretadorEGravaSomenteNoCacheTemporario() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val cacheRoot = context.cacheDir.canonicalFile
        val testDirectory = File(
            cacheRoot,
            "chaquopy-integration-${UUID.randomUUID()}"
        )
        val historyFile = File(testDirectory, "synthetic-notifications.jsonl")
        var ownsTestDirectory = false

        try {
            assertFalse("O diretório temporário já existe", testDirectory.exists())
            ownsTestDirectory = testDirectory.mkdirs()
            assertTrue("Não foi possível criar o diretório temporário", ownsTestDirectory)
            assertTrue(testDirectory.canonicalPath.startsWith(cacheRoot.path + File.separator))

            val realHistoryPath = File(
                context.filesDir,
                "notificacoes_nubank.jsonl"
            ).canonicalPath
            assertFalse(historyFile.canonicalPath == realHistoryPath)

            if (!Python.isStarted()) {
                Python.start(AndroidPlatform(context))
            }
            assertTrue("Chaquopy não inicializou", Python.isStarted())

            val processingModule = Python.getInstance().getModule("processamento")
            val result = processingModule.callAttr(
                "receber_notificacao",
                "com.nu.production",
                "Aviso fictício de compra no crédito",
                "Compra de R$ 42,75 aprovada no crédito em LOJA DE TESTE",
                1_700_000_000_000L,
                "synthetic-notification-id",
                historyFile.absolutePath
            )

            assertEquals(
                "Notificação armazenada ou atualizada com sucesso!",
                result.toString()
            )
            assertTrue("O arquivo temporário não foi criado", historyFile.isFile)

            val lines = historyFile.readLines(Charsets.UTF_8)
            assertEquals("Esperava exatamente um registro sintético", 1, lines.size)

            val record = JSONObject(lines.single())
            assertEquals("compra_credito", record.getString("tipo"))
            assertEquals("aprovada", record.getString("status"))
            assertEquals("42.75", record.getString("valor"))
            assertEquals("LOJA DE TESTE", record.getString("estabelecimento"))
            assertEquals("synthetic-notification-id", record.getString("identificador"))

            val reportResult = Python.getInstance()
                .getModule("relatorios")
                .callAttr(
                    "gerar_relatorio_diario_json",
                    historyFile.absolutePath,
                    1_699_999_999_000L,
                    1_700_000_001_000L,
                    null
                )
            val report = JSONObject(reportResult.toString())
            assertEquals("42.75", report.getString("total"))
            assertEquals(1, report.getInt("quantidade"))
            assertEquals(
                "compra_credito",
                report.getJSONArray("despesas").getJSONObject(0).getString("tipo")
            )
        } finally {
            if (ownsTestDirectory) {
                if (historyFile.exists()) {
                    assertTrue("Não foi possível remover o arquivo temporário", historyFile.delete())
                }
                if (testDirectory.exists()) {
                    assertTrue("Não foi possível remover o diretório temporário", testDirectory.delete())
                }
            }
            if (ownsTestDirectory) {
                assertFalse("O diretório temporário permaneceu após o teste", testDirectory.exists())
            }
        }
    }
}
