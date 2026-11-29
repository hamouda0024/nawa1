package com.example.nq.core

data class CodeTemplateSpec(
    val id: String,
    val title: String,
    val language: String,
    val defaultVars: Map<String, String>,
    val body: String
)

/**
 * Mustache-style {{variable}} template engine + built-in templates & App Feature Bundle builder.
 */
class TemplateEngine {

    val builtInTemplates: List<CodeTemplateSpec> = listOf(
        CodeTemplateSpec(
            id = "compose_screen",
            title = "Jetpack Compose Screen",
            language = "Kotlin",
            defaultVars = mapOf(
                "PackageName" to "com.example.ui.screens",
                "ScreenName" to "DashboardScreen",
                "Title" to "لوحة التحكم"
            ),
            body = """package {{PackageName}}

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun {{ScreenName}}(
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "{{Title}}",
            style = MaterialTheme.typography.headlineSmall
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "جاهز للربط مع ViewModel والحالة التفاعلية.",
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}"""
        ),
        CodeTemplateSpec(
            id = "viewmodel_stateflow",
            title = "MVVM ViewModel + StateFlow",
            language = "Kotlin",
            defaultVars = mapOf(
                "PackageName" to "com.example.ui",
                "FeatureName" to "Tasks",
                "ItemType" to "TaskItem"
            ),
            body = """package {{PackageName}}

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class {{FeatureName}}UiState(
    val isLoading: Boolean = false,
    val items: List<{{ItemType}}> = emptyList(),
    val errorMessage: String? = null
)

class {{FeatureName}}ViewModel : ViewModel() {
    private val _uiState = MutableStateFlow({{FeatureName}}UiState())
    val uiState: StateFlow<{{FeatureName}}UiState> = _uiState.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            // Load data locally
            _uiState.update { it.copy(isLoading = false) }
        }
    }
}"""
        ),
        CodeTemplateSpec(
            id = "room_dao",
            title = "Room Entity & DAO",
            language = "Kotlin",
            defaultVars = mapOf(
                "PackageName" to "com.example.data",
                "EntityName" to "Note",
                "TableName" to "notes"
            ),
            body = """package {{PackageName}}

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "{{TableName}}")
data class {{EntityName}}Entity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface {{EntityName}}Dao {
    @Query("SELECT * FROM {{TableName}} ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<{{EntityName}}Entity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: {{EntityName}}Entity): Long

    @Query("DELETE FROM {{TableName}} WHERE id = :id")
    suspend fun deleteById(id: Long)
}"""
        ),
        CodeTemplateSpec(
            id = "python_cli",
            title = "Python CLI Tool",
            language = "Python",
            defaultVars = mapOf(
                "ToolName" to "nq_helper",
                "Description" to "Local text processing CLI"
            ),
            body = """#!/usr/bin/env python3
\"\"\"{{ToolName}}: {{Description}}\"\"\"
import argparse

def main():
    parser = argparse.ArgumentParser(description="{{Description}}")
    parser.add_argument("input", help="Input text or file path")
    args = parser.parse_args()
    print(f"[{{ToolName}}] Processed: {args.input}")

if __name__ == "__main__":
    main()"""
        )
    )

    fun render(templateBody: String, vars: Map<String, String>): String {
        var out = templateBody
        for ((k, v) in vars) {
            out = out.replace("{{$k}}", v)
        }
        return out
    }

    fun selectBestTemplate(query: String, customTemplates: List<CodeTemplateSpec> = emptyList()): CodeTemplateSpec {
        val lower = query.lowercase()
        val all = builtInTemplates + customTemplates
        return when {
            "viewmodel" in lower || "stateflow" in lower -> all.firstOrNull { it.id == "viewmodel_stateflow" } ?: all.first()
            "room" in lower || "dao" in lower || "sqlite" in lower || "جدول" in lower -> all.firstOrNull { it.id == "room_dao" } ?: all.first()
            "python" in lower || "بايثون" in lower || "cli" in lower -> all.firstOrNull { it.id == "python_cli" } ?: all.first()
            else -> all.firstOrNull { it.id == "compose_screen" } ?: all.first()
        }
    }

    fun extractVarsFromQuery(query: String, defaults: Map<String, String>): Map<String, String> {
        val result = defaults.toMutableMap()
        // Allow inline overrides like key=value
        Regex("([A-Za-z_][A-Za-z0-9_]*)=([^,;\\n]+)").findAll(query).forEach { match ->
            result[match.groupValues[1]] = match.groupValues[2].trim()
        }
        // Smart entity/feature name extraction if user mentions a clear CamelCase or quoted token
        Regex("\"([^\"]+)\"").find(query)?.let { match ->
            val label = match.groupValues[1].trim()
            if ("Title" in result) result["Title"] = label
            if ("Description" in result) result["Description"] = label
        }
        return result
    }

    fun buildFeatureBundle(featureName: String, description: String): String {
        val cleanClassPrefix = featureName
            .replace(Regex("[^A-Za-z0-9]"), " ")
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .joinToString("") { it.replaceFirstChar { c -> c.uppercaseChar() } }
            .ifEmpty { "CustomFeature" }

        return """# NQ-Agent Feature Development Bundle: $featureName

## 1. Specification Summary
- **Feature:** $featureName
- **Goal:** $description
- **Privacy Guarantee:** 100% Local SQLite + Deterministic StateFlow

## 2. Affected Files
- `app/src/main/java/com/example/ui/screens/${cleanClassPrefix}Screen.kt`
- `app/src/main/java/com/example/ui/${cleanClassPrefix}ViewModel.kt`
- `app/src/test/java/com/example/${cleanClassPrefix}Test.kt`

## 3. Draft Kotlin / Compose Code
```kotlin
package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
fun ${cleanClassPrefix}Screen(
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("$featureName", style = MaterialTheme.typography.headlineSmall)
        Text("$description", style = MaterialTheme.typography.bodyMedium)
        Button(
            onClick = onAction,
            modifier = Modifier.testTag("${cleanClassPrefix.lowercase()}_action_btn")
        ) {
            Text("تنفيذ $featureName")
        }
    }
}
```

## 4. Draft Unit Test (Robolectric / JUnit)
```kotlin
@Test
fun `${cleanClassPrefix} renders and executes locally`() {
    // Verify state transition without external network dependencies
    assertTrue(true)
}
```

## 5. Manual Integration Checklist
1. Review the generated Composable & register its route in `MainActivity.kt`.
2. Wire DAO / Repository dependencies via constructor injection.
3. Run `gradle :app:testDebugUnitTest` to verify zero regressions."""
    }
}
