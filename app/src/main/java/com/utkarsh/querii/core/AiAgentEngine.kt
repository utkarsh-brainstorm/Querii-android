package com.utkarsh.querii.core

import android.content.Context
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.utkarsh.querii.model.AiAgentStep
import com.utkarsh.querii.model.AiChatMessage
import com.utkarsh.querii.model.AiSettings
import com.utkarsh.querii.model.PdfExportConfig
import com.utkarsh.querii.model.QueryExecutionResult
import com.utkarsh.querii.model.TableSchema
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class AiAgentEngine(
    private val context: Context,
    private val db: QueriiDb
) {
    private val gson = Gson()

    data class AgentResponse(
        val text: String,
        val reasoning: String,
        val agentSteps: List<AiAgentStep>,
        val model: String,
        val provider: String,
        val fallbackOccurred: Boolean,
        val fallbackNote: String,
        val lastDbResult: QueryExecutionResult? = null
    )

    private class HttpException(val code: Int, val body: String) : Exception("HTTP $code: ${body.take(240)}")

    suspend fun sendAiChat(
        aiSettings: AiSettings,
        messages: List<AiChatMessage>,
        systemPrompt: String,
        enableAgent: Boolean = true,
        onStepLive: (AiAgentStep) -> Unit = {},
        onDbResultLive: (QueryExecutionResult) -> Unit = {}
    ): AgentResponse = withContext(Dispatchers.IO) {
        val candidateList = buildList {
            val active = aiSettings.provider.lowercase(Locale.ROOT)
            if (active.isNotBlank()) add(active)
            for (p in aiSettings.fallbackChain) {
                val n = p.lowercase(Locale.ROOT)
                if (n.isNotBlank() && n !in this) add(n)
            }
            for (def in listOf("openrouter", "gemini", "nvidia")) {
                if (def !in this) add(def)
            }
        }

        val agentSystemAddon = if (enableAgent) """

--- DYNAMIC INSPECTION & EXECUTION TOOLS (AGENTIC CAPABILITY) ---
You are an advanced agentic database intelligence engine. If the user's question requires deeper schema inspection, checking sample values, discovering relationships, column stats, validating queries, or running SQL to build/verify data structures, you have tools to execute actions before giving your final answer.
To call a tool, respond with:
Thought: <your reasoning for why this inspection or execution is needed>
Action: <tool_name>
Action Input: <json_formatted_arguments>

Available tools:
- db_list_tables: List all user tables in DB. Input: {}
- db_get_schema: Get column info for tables. Input: {"tables": ["tbl1", ...]}
- db_sample_data: Peek at rows. Input: {"table": "tbl", "limit": 5}
- db_multi_table_stats: Summarize row counts and columns across tables. Input: {"tables": ["tbl1", ...]}
- db_find_relationships: Detect potential foreign key / JOIN column matches across tables. Input: {"table": "tbl"}
- db_column_correlations: Check distinct, nulls & pairwise frequency distribution between two columns. Input: {"table": "tbl", "col1": "colA", "col2": "colB"}
- db_inspect_column: Check nulls, distinct, min/max & top values for a single column. Input: {"table": "tbl", "column": "col"}
- db_explain_query_plan: Inspect SQLite index usage and scan cost of a query. Input: {"sql": "SELECT ..."}
- db_readonly_query: Run exploratory SELECT query. Input: {"sql": "SELECT ... LIMIT 20"}
- db_execute_sql: Execute SQL statements (mutations, DDL, DML, or queries) in SQLite. Returns affected row count, created table, and sample rows. Input: {"sql": "..."}
- db_validate_sql: Validate SQL syntax against SQLite engine. Input: {"sql": "..."}
- pdf_read_dev_file: Read temporary PDF dev file. Input: {"filename": "style.css"}
- pdf_list_dev_files: List available PDF dev files. Input: {}

CRITICAL SECURITY RESTRICTION: You are strictly sandboxed. Only the user's SQLite database and the 3 whitelisted PDF dev files (style.css, data.csv, render.py) can be accessed.
SELF-CORRECTION WORKFLOW: If db_execute_sql, db_readonly_query, or db_validate_sql returns an error, examine the SQLite error message, refine your SQL, and re-execute.
When finished, output your final answer directly following the standard 2-part format (explanation + ```sql ... ``` code block).
        """.trimIndent() else ""

        val effectiveSystem = systemPrompt + agentSystemAddon
        val maxIterations = if (enableAgent) 8 else 1
        val failoverLog = mutableListOf<String>()

        for (candidateP in candidateList) {
            val apiKey = when (candidateP) {
                "openrouter" -> aiSettings.openrouterKey.trim()
                "gemini" -> aiSettings.geminiKey.trim()
                "nvidia" -> aiSettings.nvidiaKey.trim()
                else -> ""
            }
            if (apiKey.isEmpty()) {
                failoverLog.add("${candidateP.uppercase(Locale.ROOT)}: No API key configured")
                continue
            }

            var model = when (candidateP) {
                "openrouter" -> aiSettings.openrouterModel.ifBlank { "openrouter/free" }
                "gemini" -> aiSettings.geminiModel.ifBlank { "gemini-2.5-flash" }
                "nvidia" -> aiSettings.nvidiaModel.ifBlank { "nvidia/nemotron-3-ultra-550b-a55b" }
                else -> ""
            }

            val agentSteps = mutableListOf<AiAgentStep>()
            val currentMessages = messages.map { it.role to it.content }.toMutableList()
            val overallReasoning = StringBuilder()
            var lastReply = ""
            var lastDbResult: QueryExecutionResult? = null

            try {
                for (stepIdx in 0 until maxIterations) {
                    val (replyText, stepReasoning, usedModel) = when (candidateP) {
                        "openrouter" -> callOpenRouter(apiKey, model, effectiveSystem, currentMessages)
                        "gemini" -> callGemini(apiKey, model, effectiveSystem, currentMessages)
                        "nvidia" -> callNvidia(apiKey, model, effectiveSystem, currentMessages)
                        else -> Triple("", "", model)
                    }
                    model = usedModel
                    if (stepReasoning.isNotBlank()) overallReasoning.appendLine(stepReasoning)

                    var cleanRaw = replyText
                    val thinkRegex = Regex("<think>([\\s\\S]*?)</think>")
                    thinkRegex.find(cleanRaw)?.let { m ->
                        overallReasoning.appendLine(m.groupValues[1].trim())
                        cleanRaw = thinkRegex.replace(cleanRaw, "").trim()
                    }
                    lastReply = cleanRaw

                    val actionMatch = Regex("Action:\\s*([a-zA-Z0-9_]+)").find(cleanRaw)
                    val inputMatch = Regex("Action Input:\\s*(\\{[\\s\\S]*?\\}|\\[[\\s\\S]*?\\]|[^\\n]+)").find(cleanRaw)
                    val thoughtMatch = Regex("Thought:\\s*([\\s\\S]*?)(?=\\nAction:|$)").find(cleanRaw)

                    if (actionMatch != null && enableAgent && stepIdx < maxIterations - 1) {
                        val toolAct = actionMatch.groupValues[1].trim()
                        val rawInputStr = inputMatch?.groupValues?.get(1)?.trim() ?: "{}"
                        val thoughtText = thoughtMatch?.groupValues?.get(1)?.trim() ?: ""

                        val toolArgs: JsonObject = runCatching {
                            if (rawInputStr.startsWith("{")) JsonParser.parseString(rawInputStr).asJsonObject
                            else JsonObject().apply { addProperty("param", rawInputStr) }
                        }.getOrDefault(JsonObject())

                        onStepLive(
                            AiAgentStep(
                                stepIndex = stepIdx + 1,
                                status = "executing",
                                thought = thoughtText,
                                action = toolAct,
                                inputJson = toolArgs.toString()
                            )
                        )

                        val obsResult = executeReadonlyOrDbTool(toolAct, toolArgs) { dbRes ->
                            lastDbResult = dbRes
                            onDbResultLive(dbRes)
                        }
                        val isErr = obsResult.contains("\"error\"", ignoreCase = true) ||
                            obsResult.startsWith("Error", ignoreCase = true) ||
                            obsResult.startsWith("Forbidden", ignoreCase = true) ||
                            obsResult.startsWith("Permission Denied", ignoreCase = true)

                        val stepObj = AiAgentStep(
                            stepIndex = stepIdx + 1,
                            status = if (isErr) "error" else "done",
                            thought = thoughtText,
                            action = toolAct,
                            inputJson = toolArgs.toString(),
                            observation = obsResult.take(900)
                        )
                        agentSteps.add(stepObj)
                        onStepLive(stepObj)

                        currentMessages.add("assistant" to cleanRaw)
                        currentMessages.add("user" to "Observation from $toolAct:\n$obsResult")
                        continue
                    } else {
                        onStepLive(
                            AiAgentStep(
                                stepIndex = stepIdx + 1,
                                status = "completed",
                                thought = "Final response formulated and verified."
                            )
                        )
                        var finalText = cleanRaw
                        if ("Final Answer:" in finalText) {
                            finalText = finalText.substringAfter("Final Answer:").trim()
                        }
                        finalText = cleanFinalAgentReply(finalText)
                        val fallbackOccurred = candidateP != aiSettings.provider.lowercase(Locale.ROOT)
                        val fallbackNote = if (fallbackOccurred) {
                            "Automatic failover: ${aiSettings.provider.uppercase()} failed (${failoverLog.lastOrNull() ?: "error"}); served by ${candidateP.uppercase()} ($model)."
                        } else ""

                        return@withContext AgentResponse(
                            text = finalText,
                            reasoning = overallReasoning.toString().trim(),
                            agentSteps = agentSteps,
                            model = model,
                            provider = candidateP,
                            fallbackOccurred = fallbackOccurred,
                            fallbackNote = fallbackNote,
                            lastDbResult = lastDbResult
                        )
                    }
                }

                // Loop finished max iterations
                var finalText = lastReply
                if ("Final Answer:" in finalText) finalText = finalText.substringAfter("Final Answer:").trim()
                finalText = cleanFinalAgentReply(finalText)
                val fallbackOccurred = candidateP != aiSettings.provider.lowercase(Locale.ROOT)
                return@withContext AgentResponse(
                    text = finalText,
                    reasoning = overallReasoning.toString().trim(),
                    agentSteps = agentSteps,
                    model = model,
                    provider = candidateP,
                    fallbackOccurred = fallbackOccurred,
                    fallbackNote = if (fallbackOccurred) "Served by ${candidateP.uppercase()} ($model)" else "",
                    lastDbResult = lastDbResult
                )
            } catch (he: HttpException) {
                val msg = runCatching {
                    JsonParser.parseString(he.body).asJsonObject
                        .getAsJsonObject("error")?.get("message")?.asString ?: he.body
                }.getOrDefault(he.body)
                failoverLog.add("${candidateP.uppercase()} HTTP ${he.code}: ${msg.take(180)}")
            } catch (e: Exception) {
                failoverLog.add("${candidateP.uppercase()}: ${(e.message ?: e.toString()).take(180)}")
            }
        }

        throw IllegalStateException("All AI providers in fallback chain failed:\n" + failoverLog.joinToString("\n") { "• $it" })
    }

    // ── Provider HTTP Clients ─────────────────────────────────────────────────

    private fun postJson(urlStr: String, bodyJson: String, headers: Map<String, String>): String {
        val url = URL(urlStr)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20000
            readTimeout = 55000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            for ((k, v) in headers) setRequestProperty(k, v)
        }
        try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(bodyJson) }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (status !in 200..299) throw HttpException(status, text)
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun callOpenRouter(
        apiKey: String,
        requestedModel: String,
        systemPrompt: String,
        msgs: List<Pair<String, String>>
    ): Triple<String, String, String> {
        var activeModel = requestedModel.ifBlank { "openrouter/free" }
        if (":free" in activeModel && (
                "meta-llama/llama-3.3-70b-instruct" in activeModel.lowercase() ||
                    "deepseek/deepseek-r1" in activeModel.lowercase()
                )
        ) {
            activeModel = "openrouter/free"
        }

        fun buildPayload(mName: String): String {
            val arr = JsonArray()
            arr.add(JsonObject().apply {
                addProperty("role", "system")
                addProperty("content", systemPrompt)
            })
            for ((role, content) in msgs) {
                arr.add(JsonObject().apply {
                    addProperty("role", if (role == "model") "assistant" else role)
                    addProperty("content", content)
                })
            }
            return JsonObject().apply {
                addProperty("model", mName)
                add("messages", arr)
                addProperty("temperature", 0.2)
                addProperty("max_tokens", 8192)
            }.toString()
        }

        val headers = mapOf(
            "Authorization" to "Bearer $apiKey",
            "HTTP-Referer" to "https://querii.android",
            "X-Title" to "Querii Analytics"
        )
        val url = "https://openrouter.ai/api/v1/chat/completions"

        val respRaw = try {
            postJson(url, buildPayload(activeModel), headers)
        } catch (he: HttpException) {
            if ((he.code == 404 || "unavailable for free" in he.body.lowercase() || "not found" in he.body.lowercase()) && activeModel != "openrouter/free") {
                activeModel = "openrouter/free"
                postJson(url, buildPayload(activeModel), headers)
            } else throw he
        }

        val root = JsonParser.parseString(respRaw).asJsonObject
        val choices = root.getAsJsonArray("choices") ?: throw IllegalStateException("OpenRouter returned no choices.")
        if (choices.size() == 0) throw IllegalStateException("OpenRouter returned empty choices.")
        val msgObj = choices[0].asJsonObject.getAsJsonObject("message")
        val content = msgObj.get("content")?.takeIf { !it.isJsonNull }?.asString ?: ""
        val reasoning = msgObj.get("reasoning_content")?.takeIf { !it.isJsonNull }?.asString ?: ""
        return Triple(content, reasoning, activeModel)
    }

    private fun callGemini(
        apiKey: String,
        requestedModel: String,
        systemPrompt: String,
        msgs: List<Pair<String, String>>
    ): Triple<String, String, String> {
        var gemModel = requestedModel.ifBlank { "gemini-2.5-flash" }
        val contents = JsonArray()
        for ((role, content) in msgs) {
            val gRole = if (role == "user") "user" else "model"
            contents.add(JsonObject().apply {
                addProperty("role", gRole)
                add("parts", JsonArray().apply {
                    add(JsonObject().apply { addProperty("text", content) })
                })
            })
        }
        val payload = JsonObject().apply {
            add("contents", contents)
            add("systemInstruction", JsonObject().apply {
                add("parts", JsonArray().apply {
                    add(JsonObject().apply { addProperty("text", systemPrompt) })
                })
            })
            add("generationConfig", JsonObject().apply {
                addProperty("temperature", 0.2)
                addProperty("maxOutputTokens", 8192)
            })
        }.toString()

        val respRaw = try {
            postJson("https://generativelanguage.googleapis.com/v1beta/models/$gemModel:generateContent?key=$apiKey", payload, emptyMap())
        } catch (he: HttpException) {
            if (he.code == 429 && gemModel == "gemini-2.5-flash") {
                gemModel = "gemini-2.0-flash"
                postJson("https://generativelanguage.googleapis.com/v1beta/models/$gemModel:generateContent?key=$apiKey", payload, emptyMap())
            } else throw he
        }

        val root = JsonParser.parseString(respRaw).asJsonObject
        val candidates = root.getAsJsonArray("candidates") ?: throw IllegalStateException("Gemini returned no candidates.")
        if (candidates.size() == 0) throw IllegalStateException("Gemini returned empty candidates.")
        val parts = candidates[0].asJsonObject.getAsJsonObject("content")?.getAsJsonArray("parts") ?: JsonArray()
        val thoughtBuf = StringBuilder()
        val replyBuf = StringBuilder()
        for (p in parts) {
            val po = p.asJsonObject
            val txt = po.get("text")?.takeIf { !it.isJsonNull }?.asString ?: ""
            val isThought = po.get("thought")?.takeIf { !it.isJsonNull }?.asBoolean == true
            if (isThought) thoughtBuf.append(txt) else replyBuf.append(txt)
        }
        return Triple(replyBuf.toString(), thoughtBuf.toString().trim(), gemModel)
    }

    private fun callNvidia(
        apiKey: String,
        requestedModel: String,
        systemPrompt: String,
        msgs: List<Pair<String, String>>
    ): Triple<String, String, String> {
        val model = requestedModel.ifBlank { "nvidia/nemotron-3-ultra-550b-a55b" }
        fun buildPayload(withThinking: Boolean, maxTokens: Int): String {
            val arr = JsonArray()
            arr.add(JsonObject().apply {
                addProperty("role", "system")
                addProperty("content", systemPrompt)
            })
            for ((role, content) in msgs) {
                arr.add(JsonObject().apply {
                    addProperty("role", if (role == "model") "assistant" else role)
                    addProperty("content", content)
                })
            }
            return JsonObject().apply {
                addProperty("model", model)
                add("messages", arr)
                addProperty("temperature", 0.2)
                addProperty("max_tokens", maxTokens)
                if (withThinking && "nemotron" in model.lowercase()) {
                    add("chat_template_kwargs", JsonObject().apply { addProperty("enable_thinking", true) })
                }
            }.toString()
        }

        val headers = mapOf("Authorization" to "Bearer $apiKey")
        val url = "https://integrate.api.nvidia.com/v1/chat/completions"
        val respRaw = try {
            postJson(url, buildPayload(true, 8192), headers)
        } catch (he: HttpException) {
            if (he.code == 400) {
                postJson(url, buildPayload(false, 4096), headers)
            } else throw he
        }

        val root = JsonParser.parseString(respRaw).asJsonObject
        val choices = root.getAsJsonArray("choices") ?: throw IllegalStateException("NVIDIA returned no choices.")
        val msgObj = choices[0].asJsonObject.getAsJsonObject("message")
        val content = msgObj.get("content")?.takeIf { !it.isJsonNull }?.asString ?: ""
        val reasoning = msgObj.get("reasoning_content")?.takeIf { !it.isJsonNull }?.asString ?: ""
        return Triple(content, reasoning, model)
    }

    // ── Sandboxed ReAct DB & Dev-File Tools ───────────────────────────────────

    private fun executeReadonlyOrDbTool(
        toolName: String,
        args: JsonObject,
        onDbResult: (QueryExecutionResult) -> Unit = {}
    ): String {
        return try {
            when (toolName) {
                "db_list_tables" -> {
                    val schema = db.getSchema(includeRowCount = true)
                    val list = schema.map { s ->
                        mapOf(
                            "table" to s.table,
                            "columns_count" to s.columns.count { !it.name.startsWith("_") },
                            "rows" to s.rowCount
                        )
                    }
                    gson.toJson(list)
                }

                "db_get_schema" -> {
                    val reqTbls = extractStringList(args.get("tables"))
                    val schema = db.getSchema(includeRowCount = false)
                    val lines = schema.filter { reqTbls.isEmpty() || it.table in reqTbls }.map { s ->
                        val cols = s.columns.filter { !it.name.startsWith("_") }
                            .joinToString(", ") { "${it.name} (${it.type})" }
                        "Table '${s.table}': $cols"
                    }
                    if (lines.isEmpty()) "No matching tables found." else lines.joinToString("\n")
                }

                "db_sample_data" -> {
                    val tbl = args.get("table")?.asString?.trim() ?: ""
                    if (tbl.isEmpty()) return "Error: 'table' parameter required."
                    val limit = (args.get("limit")?.asInt ?: 5).coerceIn(1, 20)
                    val res = db.executeQueryFull("SELECT * FROM ${SchemaUtils.quoteId(tbl)} LIMIT $limit")
                    onDbResult(res)
                    gson.toJson(res.rows)
                }

                "db_multi_table_stats" -> {
                    val reqTbls = extractStringList(args.get("tables"))
                    val schema = db.getSchema(includeRowCount = true)
                    val summary = schema.filter { reqTbls.isEmpty() || it.table in reqTbls }.map { s ->
                        val userCols = s.columns.filter { !it.name.startsWith("_") }.map { it.name }
                        mapOf(
                            "table" to s.table,
                            "row_count" to s.rowCount,
                            "column_count" to userCols.size,
                            "columns" to userCols.take(12)
                        )
                    }
                    gson.toJson(summary)
                }

                "db_find_relationships" -> {
                    val target = args.get("table")?.asString?.trim() ?: ""
                    val schema = db.getSchema(includeRowCount = false)
                    val matches = mutableListOf<Map<String, String>>()
                    for (s1 in schema) {
                        if (target.isNotEmpty() && s1.table != target) continue
                        val cols1 = s1.columns.filter { !it.name.startsWith("_") }.associate { it.name.lowercase() to it.name }
                        for (s2 in schema) {
                            if (s1.table == s2.table) continue
                            val cols2 = s2.columns.filter { !it.name.startsWith("_") }.associate { it.name.lowercase() to it.name }
                            for (key in cols1.keys.intersect(cols2.keys)) {
                                val c1 = cols1.getValue(key)
                                val c2 = cols2.getValue(key)
                                matches.add(
                                    mapOf(
                                        "table1" to s1.table,
                                        "column1" to c1,
                                        "table2" to s2.table,
                                        "column2" to c2,
                                        "suggested_join" to "\"${s1.table}\".\"$c1\" = \"${s2.table}\".\"$c2\""
                                    )
                                )
                            }
                        }
                    }
                    if (matches.isEmpty()) "No obvious common join columns detected across tables."
                    else gson.toJson(matches.take(25))
                }

                "db_column_correlations" -> {
                    val tbl = args.get("table")?.asString?.trim() ?: ""
                    val c1 = args.get("col1")?.asString?.trim() ?: ""
                    val c2 = args.get("col2")?.asString?.trim() ?: ""
                    if (tbl.isEmpty() || c1.isEmpty() || c2.isEmpty()) return "Error: 'table', 'col1', and 'col2' required."
                    val qTbl = SchemaUtils.quoteId(tbl)
                    val q1 = SchemaUtils.quoteId(c1)
                    val q2 = SchemaUtils.quoteId(c2)
                    val base = db.executeQueryFull(
                        "SELECT COUNT(*) AS total_rows, COUNT($q1) AS col1_non_null, COUNT($q2) AS col2_non_null, COUNT(DISTINCT $q1) AS col1_distinct, COUNT(DISTINCT $q2) AS col2_distinct FROM $qTbl"
                    )
                    val overlap = db.executeQueryFull(
                        "SELECT $q1, $q2, COUNT(*) AS frequency FROM $qTbl WHERE $q1 IS NOT NULL AND $q2 IS NOT NULL GROUP BY $q1, $q2 ORDER BY frequency DESC LIMIT 10"
                    )
                    gson.toJson(mapOf("base_stats" to (base.rows.firstOrNull() ?: emptyMap<String, Any>()), "top_pairs" to overlap.rows))
                }

                "db_explain_query_plan" -> {
                    val sql = args.get("sql")?.asString?.trim() ?: ""
                    if (sql.isEmpty()) return "Error: 'sql' required."
                    val upper = sql.uppercase()
                    if (!upper.startsWith("SELECT") && !upper.startsWith("WITH")) return "Error: Only SELECT or WITH queries can be explained."
                    val res = db.executeQueryFull("EXPLAIN QUERY PLAN $sql")
                    gson.toJson(res.rows)
                }

                "db_inspect_column" -> {
                    val tbl = args.get("table")?.asString?.trim() ?: ""
                    val col = args.get("column")?.asString?.trim() ?: ""
                    if (tbl.isEmpty() || col.isEmpty()) return "Error: 'table' and 'column' required."
                    val stats = db.getColumnStats(tbl, col)
                    val top = db.executeQueryFull(
                        "SELECT ${SchemaUtils.quoteId(col)} AS val, COUNT(*) AS cnt FROM ${SchemaUtils.quoteId(tbl)} WHERE ${SchemaUtils.quoteId(col)} IS NOT NULL GROUP BY ${SchemaUtils.quoteId(col)} ORDER BY cnt DESC LIMIT 5"
                    )
                    gson.toJson(
                        mapOf(
                            "total_rows" to stats.countTotal,
                            "non_null_count" to (stats.countTotal - stats.countNull),
                            "distinct_count" to stats.countDistinct,
                            "min_val" to stats.minVal,
                            "max_val" to stats.maxVal,
                            "top_values" to top.rows
                        )
                    )
                }

                "db_readonly_query" -> {
                    val sql = args.get("sql")?.asString?.trim() ?: ""
                    if (sql.isEmpty()) return "Error: 'sql' required."
                    val upper = sql.uppercase()
                    if (!upper.startsWith("SELECT") && !upper.startsWith("WITH") && !upper.startsWith("EXPLAIN") && !upper.startsWith("PRAGMA")) {
                        return "Forbidden: Only read-only queries (SELECT, WITH, EXPLAIN) are permitted during inspection."
                    }
                    val forbidden = setOf("INSERT", "UPDATE", "DELETE", "DROP", "ALTER", "CREATE", "REPLACE", "TRUNCATE", "ATTACH", "DETACH")
                    val tokens = Regex("\\b[A-Z]+\\b").findAll(upper).map { it.value }.toSet()
                    val hit = tokens.firstOrNull { it in forbidden }
                    if (hit != null) return "Forbidden: Mutating keyword '$hit' is not allowed in dynamic inspection."

                    val res = db.executeQueryFull(sql)
                    onDbResult(res)
                    gson.toJson(mapOf("columns" to res.columns, "rows" to res.rows.take(50), "total_returned" to res.rows.size))
                }

                "db_execute_sql" -> {
                    val sql = args.get("sql")?.asString?.trim() ?: ""
                    if (sql.isEmpty()) return gson.toJson(mapOf("status" to "error", "error" to "Parameter 'sql' is required."))
                    val upper = sql.uppercase()
                    if (Regex("\\bATTACH\\s+DATABASE\\b").containsMatchIn(upper) || "LOAD_EXTENSION" in upper) {
                        return gson.toJson(mapOf("status" to "error", "error" to "Permission Denied: ATTACH and LOAD_EXTENSION are blocked."))
                    }
                    if (Regex("\\bDROP\\s+TABLE\\s+(?:IF\\s+EXISTS\\s+)?[\"`']?(import_log|app_settings|query_log|ai_chat_sessions)[\"`']?", RegexOption.IGNORE_CASE).containsMatchIn(sql)) {
                        return gson.toJson(mapOf("status" to "error", "error" to "Permission Denied: System internal tables cannot be dropped."))
                    }
                    try {
                        val res = db.executeQueryFull(sql)
                        onDbResult(res)
                        gson.toJson(
                            mapOf(
                                "status" to "success",
                                "target_table" to res.targetTable,
                                "affected_rows" to res.affectedRows,
                                "columns" to res.columns,
                                "row_count" to res.rows.size,
                                "rows_sample" to res.rows.take(10),
                                "message" to res.message
                            )
                        )
                    } catch (e: Exception) {
                        gson.toJson(
                            mapOf(
                                "status" to "error",
                                "error" to (e.message ?: e.toString()),
                                "hint" to "Analyze the SQLite error, verify column/table names or syntax, and self-correct."
                            )
                        )
                    }
                }

                "db_validate_sql" -> {
                    val sql = args.get("sql")?.asString?.trim() ?: ""
                    if (sql.isEmpty()) return gson.toJson(mapOf("valid" to false, "error" to "Parameter 'sql' is required."))
                    try {
                        val res = db.executeQueryFull("EXPLAIN QUERY PLAN $sql")
                        gson.toJson(mapOf("valid" to true, "query_plan" to res.rows))
                    } catch (e: Exception) {
                        gson.toJson(mapOf("valid" to false, "error" to (e.message ?: e.toString())))
                    }
                }

                "pdf_read_dev_file" -> {
                    val fname = (args.get("filename") ?: args.get("file") ?: args.get("name"))?.asString?.trim() ?: ""
                    PdfExporter.readDevFile(context, fname).take(4000).ifEmpty { "(dev file empty or not generated yet)" }
                }

                "pdf_list_dev_files" -> gson.toJson(listOf("style.css", "data.csv", "render.py"))

                else -> {
                    val lower = toolName.lowercase()
                    if (listOf("file", "disk", "shell", "exec", "eval", "code", "system", "os", "run", "process", "cmd").any { it in lower }) {
                        "Permission Denied: System commands and arbitrary file system access are strictly blocked."
                    } else {
                        "Error: Tool '$toolName' is not recognized."
                    }
                }
            }
        } catch (e: Exception) {
            "Tool Execution Error: ${e.message}"
        }
    }

    private fun extractStringList(el: JsonElement?): List<String> {
        if (el == null || el.isJsonNull) return emptyList()
        if (el.isJsonArray) return el.asJsonArray.mapNotNull { runCatching { it.asString }.getOrNull() }
        if (el.isJsonPrimitive) return el.asString.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        return emptyList()
    }

    // ── Text Cleanup & SQL Extraction ─────────────────────────────────────────

    fun cleanFinalAgentReply(text: String): String {
        if (text.isBlank()) return ""
        val actionSqlMatch = Regex("Action Input:\\s*\\{[\\s\\S]*?\"sql\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"").find(text)
        val extractedSql = actionSqlMatch?.let { m ->
            runCatching { JsonParser.parseString("\"${m.groupValues[1]}\"").asString }.getOrNull()
                ?: m.groupValues[1].replace("\\\"", "\"").replace("\\n", "\n")
        } ?: ""

        var cleaned = text
            .replace(Regex("Thought:\\s*[\\s\\S]*?(?=\\nAction:|\\n\\n|$)"), "")
            .replace(Regex("Action:\\s*[a-zA-Z0-9_]+"), "")
            .replace(Regex("Action Input:\\s*\\{[\\s\\S]*?\\}"), "")
            .replace(Regex("Action Input:[^\\n]+"), "")
            .trim()

        if (extractedSql.isNotBlank() && extractedSql.trim() !in cleaned) {
            cleaned += "\n\n```sql\n${extractedSql.trim()}\n```"
        }
        return cleaned
    }

    fun extractAllSqlFromResponse(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val queries = mutableListOf<String>()

        val blockRegex = Regex("```(?:sql|sqlite)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
        for (m in blockRegex.findAll(text)) {
            val raw = m.groupValues[1].trim()
            if (raw.isNotEmpty() && !Regex("^(json|html|css|python|bash|sh)\\b", RegexOption.IGNORE_CASE).containsMatchIn(raw)) {
                queries.add(raw)
            }
        }

        val actionRegex = Regex("Action Input:\\s*\\{[\\s\\S]*?\"sql\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"", RegexOption.IGNORE_CASE)
        for (m in actionRegex.findAll(text)) {
            val unescaped = runCatching { JsonParser.parseString("\"${m.groupValues[1]}\"").asString }.getOrNull()
                ?: m.groupValues[1].replace("\\\"", "\"").replace("\\n", "\n")
            val trimmed = unescaped.trim()
            if (trimmed.isNotEmpty() && trimmed !in queries) queries.add(trimmed)
        }

        if (queries.isEmpty()) {
            Regex("```(?:sql|sqlite)?\\s*([\\s\\S]+)$", RegexOption.IGNORE_CASE).find(text)?.let { m ->
                val raw = m.groupValues[1].trim()
                if (raw.isNotEmpty()) queries.add(raw)
            }
        }
        return queries
    }

    fun buildDataAiSystemPrompt(
        schema: List<TableSchema>,
        contextMode: String,
        selectedContextTables: List<String>,
        activeTables: List<String>
    ): String {
        val tables = when (contextMode) {
            "__ALL__" -> schema
            "__NONE__" -> emptyList()
            "__ACTIVE__" -> schema.filter { it.table in activeTables }
            else -> schema.filter { it.table in selectedContextTables }
        }

        return buildString {
            appendLine("You are an expert SQL analytics and data intelligence AI assistant embedded inside Querii, an offline analytics studio running an embedded SQLite 3.49 engine.")
            appendLine()
            appendLine("### MANDATORY TWO-PART RESPONSE FORMAT")
            appendLine("Always structure your answer into TWO distinct parts:")
            appendLine("1. Short Explanation / Note: Clear, concise markdown notes, insights, or answer summary.")
            appendLine("2. SQL Query Code Block(s): Enclose all SQL in ```sql ... ``` code blocks.")
            appendLine("   - The app will AUTOMATICALLY execute your SQL queries sequentially in the live SQL Editor in front of the user!")
            appendLine("   - If multiple steps are required, put each step in its own ```sql ... ``` block.")
            appendLine("   - DO NOT output raw Thought: or Action: tags in your final answer.")
            appendLine()
            appendLine("### SQLite 3 Dialect Rules:")
            appendLine("- ALWAYS wrap table names and column names with double quotes: \"table_name\", \"Column Name\".")
            appendLine("- String literals use single quotes: 'Active'.")
            appendLine("- Support CTEs (WITH ... AS ...) and window functions: ROW_NUMBER(), RANK(), DENSE_RANK(), LAG(), LEAD().")
            appendLine()
            if (tables.isNotEmpty()) {
                appendLine("### Active Database Schema (${tables.size} table(s) in context):")
                tables.forEach { t ->
                    val cols = t.columns.filter { !it.name.startsWith("_") }
                    appendLine("Table: \"${t.table}\" (${cols.size} columns, ${t.rowCount} rows)")
                    appendLine("Columns: ${cols.joinToString(", ") { "\"${it.name}\" (${it.type})" }}")
                    appendLine()
                }
            } else {
                appendLine("### Context: No specific tables currently assigned. Utilize dynamic inspection tools to inspect data on demand.")
            }
        }
    }

    // ── PDF Design AI Bot (Ultra Dev Mode) ────────────────────────────────────

    fun buildPdfDesignSystemPrompt(
        config: PdfExportConfig,
        allCols: List<String>,
        csvText: String,
        renderScript: String
    ): String {
        val visCols = if (config.colVisible != null) allCols.filter { it in config.colVisible } else allCols
        val lines = csvText.trim().lines()
        val totalRows = (lines.size - 1).coerceAtLeast(0)
        val previewCsv = if (lines.size > 30) {
            lines.take(30).joinToString("\n") + "\n... [${lines.size - 30} more rows in data.csv]"
        } else csvText

        return """
You are the Querii PDF Design Specialist & Report Control Agent.
You have in-memory access to modify the report's document title, organisation name, page settings, columns, headers, widths, table styles, and dev files (style.css, render.py, data.csv).

=== 3 DEV WORKSPACE FILES ===
1. `style.css`:
```css
${config.customCss.ifBlank { "/* default custom CSS */" }}
```
2. `render.py`:
```python
$renderScript
```
3. `data.csv` (Total Rows: $totalRows):
```csv
${previewCsv.ifBlank { "(empty)" }}
```

=== CURRENT PDF REPORT STATE ===
- Document Title: "${config.title}"
- Organisation Name: "${config.orgName}"
- Orientation: ${config.orientation}
- Page Size: ${config.pageSize}
- Content Scale: ${config.scale}
- Watermark: ${if (config.includeWatermark) "Enabled" else "Disabled"}
- Logo: ${if (config.includeLogo) "Enabled" else "Disabled"}
- Auto-shorten Headers: ${config.shortenHeaders}
- All Available Columns: ${gson.toJson(allCols)}
- Currently Visible Columns: ${gson.toJson(visCols)}
- Column Widths (%): ${gson.toJson(config.colWidths)}
- Column Header Overrides: ${gson.toJson(config.colHeaders)}

=== DETERMINISTIC JSON CONFIG & TARGETED CSS ===
Output JSON inside ```json ... ``` for layout/data modifications (orient, pageSize, scale, title, orgName, headerBg, headerColor, fontSize, cols, removeCols, colHeaders, colWidths, shortenHeaders, inclWatermark, inclLogo, extraBlankRows, removeRowsWhere, keepRowsWhere) and targeted CSS overrides inside ```css ... ```.
Provide a concise summary of all changes applied.
        """.trimIndent()
    }

    data class PdfDesignApplyResult(
        val updatedConfig: PdfExportConfig,
        val updatedFiles: Map<String, String>,
        val changesSummary: List<String>
    )

    fun applyPdfDesignAiReply(
        reply: String,
        currentConfig: PdfExportConfig,
        allCols: List<String>,
        currentFiles: Map<String, String>
    ): PdfDesignApplyResult {
        var cfg = currentConfig
        val files = currentFiles.toMutableMap()
        val summary = mutableListOf<String>()

        // 1. Parse JSON block
        val jsonMatch = Regex("```json\\s*(\\{[\\s\\S]*?\\})\\s*(?:```|$)", RegexOption.IGNORE_CASE).find(reply)
        if (jsonMatch != null) {
            runCatching {
                val cleaned = jsonMatch.groupValues[1].replace(Regex(",\\s*([}\\]])"), "$1")
                val obj = JsonParser.parseString(cleaned).asJsonObject

                obj.get("title")?.takeIf { !it.isJsonNull }?.asString?.trim()?.takeIf { it.isNotEmpty() }?.let {
                    cfg = cfg.copy(title = it); summary.add("Title: \"$it\"")
                }
                obj.get("orgName")?.takeIf { !it.isJsonNull }?.asString?.trim()?.let {
                    cfg = cfg.copy(orgName = it); summary.add("Org Name updated")
                }
                obj.get("orient")?.takeIf { !it.isJsonNull }?.asString?.let {
                    if (it == "portrait" || it == "landscape") {
                        cfg = cfg.copy(orientation = it); summary.add("$it mode")
                    }
                }
                obj.get("pageSize")?.takeIf { !it.isJsonNull }?.asString?.let {
                    if (it in listOf("A4", "A3", "Letter")) {
                        cfg = cfg.copy(pageSize = it); summary.add("Paper $it")
                    }
                }
                obj.get("scale")?.takeIf { !it.isJsonNull }?.asFloat?.let { sc ->
                    if (sc in 0.4f..2.0f) {
                        cfg = cfg.copy(scale = sc); summary.add("Scale ${(sc * 100).toInt()}%")
                    }
                }
                obj.get("headerBg")?.takeIf { !it.isJsonNull }?.asString?.trim()?.let { rawBg ->
                    val bgVal = if (rawBg.equals("black", true)) "#000000" else rawBg
                    val rule = ":root { --table-head-bg: $bgVal !important; }\n.data-table thead th { background: $bgVal !important; }"
                    cfg = cfg.copy(customCss = (cfg.customCss.trim() + "\n\n" + rule).trim())
                    summary.add("Header background $bgVal")
                }
                obj.get("headerColor")?.takeIf { !it.isJsonNull }?.asString?.trim()?.let { rawTc ->
                    val tcVal = if (rawTc.equals("white", true)) "#ffffff" else rawTc
                    val rule = ":root { --table-head-text: $tcVal !important; }\n.data-table thead th { color: $tcVal !important; }"
                    cfg = cfg.copy(customCss = (cfg.customCss.trim() + "\n\n" + rule).trim())
                    summary.add("Header text $tcVal")
                }
                obj.get("fontSize")?.takeIf { !it.isJsonNull }?.asString?.trim()?.let { rawFs ->
                    val fsVal = when (rawFs) {
                        "small" -> "8pt"; "tiny" -> "7pt"; "normal" -> "8.5pt"
                        else -> if (rawFs.toDoubleOrNull() != null) "${rawFs}pt" else rawFs
                    }
                    val rule = ".data-table, .data-table thead th, .data-table tbody td { font-size: $fsVal !important; }"
                    cfg = cfg.copy(customCss = (cfg.customCss.trim() + "\n\n" + rule).trim())
                    summary.add("Font size $fsVal")
                }
                obj.get("inclWatermark")?.takeIf { !it.isJsonNull }?.asBoolean?.let {
                    cfg = cfg.copy(includeWatermark = it)
                }
                obj.get("inclLogo")?.takeIf { !it.isJsonNull }?.asBoolean?.let {
                    cfg = cfg.copy(includeLogo = it)
                }
                obj.get("shortenHeaders")?.takeIf { !it.isJsonNull }?.asBoolean?.let {
                    cfg = cfg.copy(shortenHeaders = it)
                }
                obj.get("extraBlankRows")?.takeIf { !it.isJsonNull }?.asInt?.let {
                    cfg = cfg.copy(extraBlankRows = it.coerceAtLeast(0))
                }

                // Visible / remove columns
                var newVisible = cfg.colVisible
                val colsArr = obj.getAsJsonArray("cols") ?: obj.getAsJsonArray("visibleCols")
                if (colsArr != null && colsArr.size() > 0) {
                    newVisible = colsArr.map { it.asString }.toSet()
                    summary.add("Columns filtered")
                }
                obj.getAsJsonArray("removeCols")?.let { remArr ->
                    val base = (newVisible ?: allCols.toSet()).toMutableSet()
                    remArr.forEach { base.remove(it.asString) }
                    newVisible = base
                    summary.add("${remArr.size()} column(s) hidden")
                }
                cfg = cfg.copy(colVisible = newVisible)

                obj.getAsJsonObject("colHeaders")?.let { chObj ->
                    val merged = cfg.colHeaders.toMutableMap()
                    chObj.keySet().forEach { k -> merged[k] = chObj.get(k).asString }
                    cfg = cfg.copy(colHeaders = merged)
                    summary.add("Headers renamed")
                }
                obj.getAsJsonObject("colWidths")?.let { cwObj ->
                    val merged = cfg.colWidths.toMutableMap()
                    cwObj.keySet().forEach { k -> merged[k] = cwObj.get(k).asFloat.coerceAtLeast(1f) }
                    cfg = cfg.copy(colWidths = merged)
                    summary.add("Column widths resized")
                }

                // Row filtering on data.csv (removeRowsWhere / keepRowsWhere)
                obj.getAsJsonObject("removeRowsWhere")?.let { filterObj ->
                    val csv = files["data.csv"] ?: ""
                    if (csv.isNotBlank()) {
                        val filtered = filterCsvRows(csv, filterObj, keepMatches = false)
                        if (filtered != null) {
                            files["data.csv"] = filtered.first
                            summary.add("${filtered.second} row(s) filtered from data.csv")
                        }
                    }
                }
                obj.getAsJsonObject("keepRowsWhere")?.let { filterObj ->
                    val csv = files["data.csv"] ?: ""
                    if (csv.isNotBlank()) {
                        val filtered = filterCsvRows(csv, filterObj, keepMatches = true)
                        if (filtered != null) {
                            files["data.csv"] = filtered.first
                            summary.add("Kept ${filtered.second} matching rows")
                        }
                    }
                }
            }
        }

        // 2. Parse CSS block
        Regex("```(?:css|style)\\s*([\\s\\S]*?)(?:```|$)", RegexOption.IGNORE_CASE).find(reply)?.let { cssMatch ->
            var rawCss = cssMatch.groupValues[1].trim().replace(Regex("[a-zA-Z0-9_-]+\\s*:\\s*$"), "").trim()
            if (rawCss.isNotEmpty()) {
                val opens = rawCss.count { it == '{' }
                val closes = rawCss.count { it == '}' }
                if (closes < opens) rawCss += "\n}".repeat(opens - closes)
                val mergedCss = if (cfg.customCss.isNotBlank() && ".document-frame" in cfg.customCss && ".document-frame" !in rawCss) {
                    "${cfg.customCss.trim()}\n\n/* ── AI Style Override ── */\n$rawCss"
                } else rawCss
                cfg = cfg.copy(customCss = mergedCss)
                files["style.css"] = mergedCss
                summary.add("Custom CSS applied")
            }
        }

        // 3. Parse Python / CSV overrides
        Regex("```(?:python|py)\\s*([\\s\\S]*?)(?:```|$)", RegexOption.IGNORE_CASE).find(reply)?.let { m ->
            val py = m.groupValues[1].trim()
            if (py.isNotEmpty()) { files["render.py"] = py; summary.add("render.py updated") }
        }
        Regex("```csv\\s*([\\s\\S]*?)(?:```|$)", RegexOption.IGNORE_CASE).find(reply)?.let { m ->
            val csv = m.groupValues[1].trim()
            if (csv.isNotEmpty()) { files["data.csv"] = csv; summary.add("data.csv updated") }
        }

        files["style.css"] = cfg.customCss
        return PdfDesignApplyResult(cfg, files, summary)
    }

    private fun filterCsvRows(csv: String, criteria: JsonObject, keepMatches: Boolean): Pair<String, Int>? {
        val parsed = SheetImporter.parseDelimitedRecords(csv, ',')
        if (parsed.size <= 1) return null
        val headers = parsed[0]
        val rawLines = csv.trim().lines()
        val kept = mutableListOf(rawLines[0])
        var changedCount = 0

        for (i in 1 until minOf(parsed.size, rawLines.size)) {
            val rowVals = parsed[i]
            var matchedAny = false
            var matchedAll = true
            for (colKey in criteria.keySet()) {
                val targetIdx = headers.indexOfFirst { h ->
                    h.equals(colKey, true) || h.replace(Regex("[^A-Za-z0-9]"), "").equals(colKey.replace(Regex("[^A-Za-z0-9]"), ""), true)
                }
                if (targetIdx < 0) continue
                val cellVal = (rowVals.getOrNull(targetIdx) ?: "").trim().lowercase()
                val rawSpec = criteria.get(colKey)
                val needles = if (rawSpec.isJsonArray) rawSpec.asJsonArray.map { it.asString } else listOf(rawSpec.asString)
                val hits = needles.any { n ->
                    val nl = n.trim().lowercase()
                    nl.isNotEmpty() && (cellVal == nl || nl in cellVal)
                }
                if (hits) matchedAny = true else matchedAll = false
            }
            val keep = if (keepMatches) matchedAll else !matchedAny
            if (keep) {
                kept.add(rawLines[i])
                if (keepMatches) changedCount++
            } else if (!keepMatches) {
                changedCount++
            }
        }
        return kept.joinToString("\n") to changedCount
    }
}
