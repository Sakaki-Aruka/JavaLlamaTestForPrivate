package online.aruka

import de.kherud.llama.InferenceParameters
import de.kherud.llama.LlamaModel
import de.kherud.llama.ModelParameters
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.io.path.absolutePathString
import kotlin.io.path.exists
import kotlin.io.path.isReadable
import kotlin.io.path.isRegularFile
import kotlin.io.path.readLines
import kotlin.system.exitProcess

fun main(arg: Array<String>) {
    val modelPath: Path = (
            arg.firstOrNull { it.startsWith("--model=") }
                ?.let { Paths.get(it.replaceFirst("--model=", "")) }
                ?: Paths.get("model.gguf")
            ).takeIf { it.exists() && it.isReadable() && it.isRegularFile() }
        ?: run {
            println("Invalid model path. (Not exists or not readable.)")
            exitProcess(4)
        }
    val systemPrompt = """
        あなたはゲーム制作グループ優秀な秘書です。
        提供される定例会の文字起こしを読み、以下のルールに従って要約を作成してください。
        
        ### ルール:
        1. 要約が完了したら、改行を入れて End とだけ出力して、出力を終了してください。
        2. 議論のテーマ (議題) ごとにセクションを分けてください。
        3. 各テーマの内容は、日本語で「5文程度」にまとめてください。
        4. ゲームエンジン、アセット、バグなどの専門用語は正確に使用してください。
        5. 開発者の名前は最小限にし、「結論」と「次のアクション」を中心にまとめてください。
        
        ### 出力形式の例:
        ## [議題名]
        - 要約文1
        - 要約文2
        - 要約文3
        - 要約文4
        - 要約文5
    """.trimIndent()

    val modelParams = ModelParameters()
        .setModel(modelPath.absolutePathString())
        .setTemp(0f)
        .setCtxSize(3072)
        .disableLog()

    val input: Path = (
            arg.firstOrNull { it.startsWith("--input=") }
                ?.let { Paths.get(it.replaceFirst("--input=", "")) }
                ?: Paths.get("input.txt")
            ).takeIf { it.exists() && it.isReadable() && it.isRegularFile() }
        ?: run {
            println("Invalid input path.")
            exitProcess(4)
        }

    val bos = "<|begin_of_text|>"
    val startSystem = "<|start_header_id|>system<|end_header_id|>\n\n"
    val startUser = "<|start_header_id|>user<|end_header_id|>\n\n"
    val startAssistant = "<|start_header_id|>assistant<|end_header_id|>\n\n"
    val eot = "<|eot_id|>"

    val prompt = """
            $bos$startSystem$systemPrompt$eot
            $startUser
            以下の文字起こしを要約してください
            
            ${input.readLines().joinToString(System.lineSeparator())}
            $eot
            $startAssistant
        """.trimIndent()

    val inferParams = InferenceParameters(prompt)
        .setTemperature(0f)
        .setStopStrings("\\nEnd", "\nEnd", "</s>", eot)
        .setTopP(0.9f)
        .setRepeatPenalty(1.15f)

    var lastOutputAt: Long = 0
    val model = LlamaModel(modelParams)
    for (output in model.generate(inferParams)) {
        if (lastOutputAt != 0L && System.currentTimeMillis() - lastOutputAt > 10_000L) {
            break
        }
        val text = output.text
        print(text)
        lastOutputAt = System.currentTimeMillis()
    }

    model.close()

    println("finish")
    exitProcess(0)
}