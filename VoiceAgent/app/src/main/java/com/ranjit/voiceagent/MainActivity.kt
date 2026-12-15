package com.ranjit.voiceagent

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.widget.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class MainActivity : Activity() {
    private lateinit var key: EditText
    private lateinit var cmd: EditText
    private lateinit var out: TextView

    private val SYS = """You control an Android phone. Each turn you get the task, past actions, and the current screen as lines "index|type|text".
Reply with ONLY one JSON object: {"a":"open","app":"Instagram"} | {"a":"click","i":3} | {"a":"type","i":5,"text":"hello"} | {"a":"scroll"} | {"a":"back"} | {"a":"home"} | {"a":"done","msg":"summary"}.
Use "done" when finished or if the task needs money transfer, deletion or anything risky: explain instead of doing it."""

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val p = getSharedPreferences("p", 0)
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 60, 40, 40) }
        l.addView(TextView(this).apply { text = "Voice Agent Demo\nby Ranjit Kapar"; textSize = 22f })
        key = EditText(this).apply { hint = "Anthropic API key"; setText(p.getString("k", "")) }
        cmd = EditText(this).apply { hint = "Command, e.g. open Instagram and message Sam: hi" }
        fun btn(t: String, f: () -> Unit) = Button(this).apply { text = t; setOnClickListener { f() } }
        l.addView(key); l.addView(cmd)
        l.addView(btn("1. Enable Accessibility (once)") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        l.addView(btn("🎤 Speak") {
            startActivityForResult(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM), 1)
        })
        l.addView(btn("▶ Run") { p.edit().putString("k", key.text.toString()).apply(); run(cmd.text.toString()) })
        out = TextView(this)
        l.addView(ScrollView(this).apply { addView(out) })
        setContentView(l)
    }

    override fun onActivityResult(r: Int, c: Int, d: Intent?) {
        super.onActivityResult(r, c, d)
        d?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { cmd.setText(it); run(it) }
    }

    private fun log(t: String) = runOnUiThread { out.append(t + "\n") }

    private fun run(task: String) {
        val k = key.text.toString()
        Thread {
            val past = StringBuilder()
            try {
                repeat(15) {
                    val svc = AgentService.inst ?: run { log("Enable the accessibility service first."); return@Thread }
                    val prompt = "Task: $task\nActions so far: $past\nScreen now:\n${svc.dump()}"
                    val txt = ask(k, prompt)
                    val j = JSONObject(txt.substring(txt.indexOf('{'), txt.lastIndexOf('}') + 1))
                    log("→ $j"); past.append(j).append("; ")
                    when (j.getString("a")) {
                        "open" -> if (!svc.open(j.getString("app"))) log("App not found")
                        "click" -> svc.click(j.getInt("i"))
                        "type" -> svc.type(j.getInt("i"), j.getString("text"))
                        "scroll" -> svc.scroll()
                        "back" -> svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK)
                        "home" -> svc.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_HOME)
                        "done" -> { log("✅ " + j.optString("msg")); return@Thread }
                    }
                    Thread.sleep(1800)
                }
                log("Stopped after 15 steps.")
            } catch (e: Exception) { log("Error: ${e.message}") }
        }.start()
    }

    private fun ask(k: String, prompt: String): String {
        val c = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("x-api-key", k)
        c.setRequestProperty("anthropic-version", "2023-06-01")
        c.setRequestProperty("content-type", "application/json")
        val body = JSONObject().put("model", "claude-sonnet-4-6").put("max_tokens", 300).put("system", SYS)
            .put("messages", org.json.JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        val r = (if (c.responseCode < 400) c.inputStream else c.errorStream).bufferedReader().readText()
        return JSONObject(r).getJSONArray("content").getJSONObject(0).getString("text")
    }
}
