package com.utkarsh.querii

import com.utkarsh.querii.core.MarkdownParser
import com.utkarsh.querii.core.PdfExporter
import com.utkarsh.querii.core.QueryBuilder
import com.utkarsh.querii.core.SchemaUtils
import com.utkarsh.querii.core.SheetImporter
import com.utkarsh.querii.core.SqlSplitter
import com.utkarsh.querii.model.ColumnMeta
import com.utkarsh.querii.model.FilterNode
import com.utkarsh.querii.model.JoinClause
import com.utkarsh.querii.model.QuerySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueriiCoreTest {

    @Test
    fun schemaUtilsSanitisesIdentifiersAndTableNames() {
        assertEquals("sales_2026_q1", SchemaUtils.sanitiseTableName("Sales 2026-Q1.xlsx"))
        assertEquals("col_123", SchemaUtils.sanitiseTableName("123.csv"))

        val used = mutableSetOf<String>()
        val deduped = listOf("Name", "name", "", "Amount ($)").map {
            SchemaUtils.sanitiseIdentifier(it, used)
        }
        assertEquals(4, deduped.size)
        assertEquals("name", deduped[0])
        assertEquals("name_2", deduped[1])
        assertEquals("col", deduped[2])
        assertEquals("amount", deduped[3])
    }

    @Test
    fun schemaUtilsInfersColumnTypesAccurately() {
        assertEquals("INTEGER", SchemaUtils.inferType(listOf("101", "102", "")))
        assertEquals("REAL", SchemaUtils.inferType(listOf("98.5", "87.25", "91.0")))
        assertEquals("DATE", SchemaUtils.inferType(listOf("2026-01-15", "2026-02-20", "15/03/2026")))
        assertEquals("TIME", SchemaUtils.inferType(listOf("09:30:00", "14:45")))
        assertEquals("TEXT", SchemaUtils.inferType(listOf("Alpha", "123", "Beta")))
    }

    @Test
    fun sqlSplitterHandlesQuotesCommentsAndTriggers() {
        val script = """
            -- Lead comment; should not split
            SELECT 'a;b' AS txt;
            /* Block comment; also ignored */
            CREATE TRIGGER trg_log AFTER INSERT ON items BEGIN
                INSERT INTO audit(msg) VALUES ('added;ok');
            END;
            SELECT COUNT(*) FROM items;
        """.trimIndent()

        val stmts = SqlSplitter.splitSqlStatements(script)
        assertEquals(3, stmts.size)
        assertTrue(stmts[0].contains("SELECT 'a;b'"))
        assertTrue(stmts[1].contains("CREATE TRIGGER"))
        assertTrue(stmts[1].endsWith("END"))
        assertEquals("SELECT COUNT(*) FROM items", stmts[2])
    }

    @Test
    fun queryBuilderGeneratesNestedFiltersJoinGroupHavingSortAndLimit() {
        val join = JoinClause(
            table1 = "orders",
            col1 = "customer_id",
            table2 = "customers",
            col2 = "id"
        )
        val spec = QuerySpec(
            table = "orders",
            joinTables = listOf("customers"),
            joinClauses = listOf(join.sqlClause),
            filterGroups = listOf(
                FilterNode.Group(
                    joiner = "AND",
                    items = listOf(
                        FilterNode.Condition(
                            joiner = "AND",
                            field = "status",
                            tablePrefix = "orders",
                            operator = "equals",
                            value = "paid",
                            category = "text"
                        ),
                        FilterNode.Condition(
                            joiner = "AND",
                            field = "total",
                            tablePrefix = "orders",
                            operator = "greater than",
                            value = "orders.discount",
                            category = "number",
                            rhsType = "column"
                        )
                    )
                )
            ),
            selectExprs = listOf("SUM(\"orders\".\"total\")"),
            selectLabels = listOf("total_sum"),
            groupByExprs = listOf("\"customers\".\"region\""),
            having = QueryBuilder.buildHavingClause("SUM(\"orders\".\"total\")", ">", "1000", ""),
            limit = 250
        )

        val built = QueryBuilder.buildSql(spec)
        val sql = built.displaySql
        assertTrue(sql.contains("FROM \"orders\""))
        assertTrue(sql.contains("LEFT JOIN \"customers\" ON \"orders\".\"customer_id\" = \"customers\".\"id\""))
        assertTrue(sql.contains("LOWER(\"orders\".\"status\") = LOWER('paid')"))
        assertTrue(sql.contains("\"orders\".\"total\" > \"orders\".\"discount\""))
        assertTrue(sql.contains("GROUP BY \"customers\".\"region\""))
        assertTrue(sql.contains("HAVING SUM(\"orders\".\"total\") > 1000"))
        assertTrue(sql.contains("LIMIT 250"))
    }

    @Test
    fun queryBuilderSortHelperMutatesOnlyOrderByPreservingCtesAndUnions() {
        val base = "SELECT id, name FROM students ORDER BY id ASC LIMIT 50;"
        val sorted = QueryBuilder.buildSortedQuery(base, "name", "DESC")
        assertTrue(sorted.contains("ORDER BY \"name\" DESC LIMIT 50"))
        assertFalse(sorted.contains("ORDER BY id ASC"))

        val unionSql = "SELECT a FROM t1 UNION ALL SELECT a FROM t2"
        val sortedUnion = QueryBuilder.buildSortedQuery(unionSql, "a", "ASC")
        assertTrue(sortedUnion.contains("SELECT * FROM ("))
        assertTrue(sortedUnion.contains("ORDER BY \"a\" ASC"))
    }

    @Test
    fun queryBuilderDetectsDestructiveSqlAndExplainsQueries() {
        val dropInfo = QueryBuilder.analyzeDestructiveQuery("DROP TABLE students;")
        assertNotNull(dropInfo)
        assertEquals("DROP TABLE", dropInfo!!.action)

        val deleteAll = QueryBuilder.analyzeDestructiveQuery("DELETE FROM orders;")
        assertNotNull(deleteAll)
        assertEquals("DELETE ALL", deleteAll!!.action)

        val safeSelect = QueryBuilder.analyzeDestructiveQuery("SELECT * FROM students WHERE score > 90;")
        assertNull(safeSelect)

        val explained = QueryBuilder.generateExplanation(
            "SELECT dept, COUNT(*) FROM staff WHERE active = 1 GROUP BY dept ORDER BY dept LIMIT 20;"
        )
        assertTrue(explained.isNotEmpty())
        assertTrue(explained.any { it.label.contains("Selects") })
        assertTrue(explained.any { it.label.contains("Filters") })
        assertTrue(explained.any { it.label.contains("Groups") })
    }

    @Test
    fun queryBuilderSubstitutesTemplatesWithActiveTableColumns() {
        val cols = listOf(
            ColumnMeta(name = "roll_no", type = "INTEGER", category = "number"),
            ColumnMeta(name = "marks", type = "REAL", category = "number"),
            ColumnMeta(name = "dept", type = "TEXT", category = "text")
        )
        val tmpl = "SELECT * FROM \"your_table\" WHERE \"amount_column\" > 50 GROUP BY \"column_name\";"
        val filled = QueryBuilder.applyTemplateTableNames(tmpl, "exam_results", listOf("exam_results"), cols)
        assertEquals("SELECT * FROM \"exam_results\" WHERE \"roll_no\" > 50 GROUP BY \"roll_no\";", filled)
    }

    @Test
    fun sheetImporterReadsBomMultilineQuotedCsvAndSniffsDelimiters() {
        val csv = "\uFEFFid;full_name;note\r\n1;\"Doe, \"\"Jane\"\"\";\"Line 1\nLine 2\"\r\n2;Bob;Clean\r\n"
        val parsed = SheetImporter.readCsvFromText(csv, headerRowIndex = 0)
        assertEquals(listOf("id", "full_name", "note"), parsed.headers)
        assertEquals(2, parsed.dataRows.size)
        assertEquals("Doe, \"Jane\"", parsed.dataRows[0][1])
        assertEquals("Line 1\nLine 2", parsed.dataRows[0][2])
        assertEquals("Bob", parsed.dataRows[1][1])
    }

    @Test
    fun pdfExporterComputesResponsiveWidthsAndShortensLongHeaders() {
        val cols = listOf("student_identification_number", "fee_status")
        val rows = listOf(
            mapOf("student_identification_number" to "1001", "fee_status" to "Paid"),
            mapOf("student_identification_number" to "1002", "fee_status" to "Pending")
        )
        val specs = PdfExporter.computeDefaultColSpecs(cols, rows, shortenHeaders = true)
        assertTrue(specs.widths.size == 2)
        val total = specs.widths.values.sum()
        assertEquals(100f, total, 0.5f)
        assertTrue((specs.headers["student_identification_number"] ?: "").endsWith(".."))
    }

    @Test
    fun markdownParserRendersTablesCodeBlocksAndPreservesSnakeCaseIdentifiers() {
        val md = """
            Thought: Let's inspect student_roll_no and total_amount
            ### Analysis Summary

            Found **12 rows** with `student_roll_no` and *exact* match in _notes_.

            - Check `orders_table` and total_amount vs discount_amount
            1. First **verified** metric

            | dept_name | total_sales |
            | :--- | ---: |
            | Engineering | 4200 |
            | **Design** | 1850 |

            ```sql
            SELECT dept_name, SUM(amount) AS total_sales FROM sales GROUP BY dept_name;
            ```

            ```json
            {"ok": true}
            ```
        """.trimIndent()

        val blocks = MarkdownParser.parseBlocks(md)
        assertTrue(blocks.any { it is MarkdownParser.MdBlock.Heading && it.level == 3 && it.text == "Analysis Summary" })
        assertTrue(blocks.none { it is MarkdownParser.MdBlock.Paragraph && it.text.contains("Thought:") })

        val table = blocks.filterIsInstance<MarkdownParser.MdBlock.Table>().firstOrNull()
        assertNotNull(table)
        assertEquals(listOf("dept_name", "total_sales"), table!!.headers)
        assertEquals(listOf(MarkdownParser.TableAlign.LEFT, MarkdownParser.TableAlign.RIGHT), table.alignments)
        assertEquals(2, table.rows.size)

        val codeBlocks = blocks.filterIsInstance<MarkdownParser.MdBlock.CodeBlock>()
        assertEquals(2, codeBlocks.size)
        assertTrue(codeBlocks[0].isSql)
        assertFalse(codeBlocks[1].isSql)
        assertEquals("json", codeBlocks[1].language)

        // Ensure snake_case underscores in plain text stay Plain rather than Italic
        val inline = MarkdownParser.parseInline("Match student_roll_no against total_amount and _exact_ text")
        assertTrue(inline.none { it is MarkdownParser.MdInlineSpan.Italic && it.text.contains("roll") })
        assertTrue(inline.any { it is MarkdownParser.MdInlineSpan.Italic && it.text == "exact" })

        val plain = MarkdownParser.toPlainText(md)
        assertTrue(plain.contains("Analysis Summary"))
        assertTrue(plain.contains("Engineering\t4200"))
    }
}
