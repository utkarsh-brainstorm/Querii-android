# Querii for Android (`v5.0-beta`)

Native Android port of [Querii](https://github.com/utkarsh-brainstorm/querii) built with **Kotlin + Jetpack Compose + Material 3 + Embedded SQLite 3.49**.

## Highlights
- **Embedded SQLite 3.49 Engine** (`com.github.requery:sqlite-android:3.49.0`): WAL mode, 256MB mmap, CTEs (`WITH`), Window functions, JSON functions, and `ALTER TABLE DROP COLUMN` across Android 8.0+ (API 26+).
- **Multi-Format Sheet & DB Importer**: `.csv`, `.tsv` (auto delimiter & UTF-8 BOM sniffing + quoted multiline parser), `.xlsx`, `.xlsm`, `.ods`, `.xls` (BIFF8, XML Spreadsheet 2003, HTML table), `.json`, and `.db`/`.sqlite`, with live **Header Row (1-N)** and worksheet selector preview.
- **Built-in Live CSV Editor**: Spreadsheet creation from scratch or live DB table editing with formula/navigation shortcuts, row/column insert/delete/reorder, and TSV clipboard paste.
- **Visual Query & Filter Builder**: Nested `AND` / `OR` filter groups, column-to-column comparisons, multi-table `JOIN` builder, `SELECT` aggregation pills, `GROUP BY` + `HAVING` builder, and background column sorting.
- **SQL Editor & Toddler-Proof Safety Shield**: Line-numbered SQL editor, SQL Templates, plain-English SQL Explainer, schema column quick-insert, and 3-second countdown confirmation modal guarding destructive `DROP`, `TRUNCATE`, unconstrained `DELETE`, and `UPDATE` queries.
- **Multi-Tab Workspace & Split View**: Multiple independent tabs + vertical/side-by-side Split Comparison mode with draggable splitter.
- **Interactive AI ReAct Agent**: Tool-calling SQL analyst supporting **OpenRouter**, **Google Gemini**, and **NVIDIA NIM** with automatic provider fallback, live reasoning trace, one-tap SQL loading, and saved session history.
- **Native Vector PDF Engine + Ultra Dev Mode**: Custom vector `PdfDocument` generator (Libron typography, organization logos, diagonal watermarks, 5+ built-in presets, continuous/custom CSS variables) writing to `Download/Querii/`, plus live WebView paper preview & PDF Design AI Bot.
- **7 Built-In Themes**: Monochrome, Light, Nord Dark, Midnight Void, Warm Paper, High-Contrast Accessible (WCAG AAA, zero white-on-yellow), and Terminal Hacker.

## Build Requirements
- JDK 17
- Android SDK 34 (`minSdk = 26`, `targetSdk = 34`)
- Gradle 8.7 (`./gradlew assembleRelease`)
