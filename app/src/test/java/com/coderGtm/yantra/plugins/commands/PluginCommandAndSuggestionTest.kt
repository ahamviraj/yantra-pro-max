package com.coderGtm.yantra.plugins.commands

import com.coderGtm.yantra.plugins.manager.PluginPackageImporter
import com.coderGtm.yantra.plugins.manager.PluginRegistry
import com.coderGtm.yantra.plugins.manager.PluginStateStore
import com.coderGtm.yantra.plugins.runtime.PluginHostBridge
import com.coderGtm.yantra.plugins.runtime.PluginPermissionGate
import com.coderGtm.yantra.suggestions.CandidateSource
import com.coderGtm.yantra.suggestions.CompletionCandidate
import com.coderGtm.yantra.suggestions.CompletionContext
import com.coderGtm.yantra.suggestions.CompletionInput
import com.coderGtm.yantra.suggestions.SuggestionEngine
import com.coderGtm.yantra.suggestions.SuggestionSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PluginCommandAndSuggestionTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun commandHost_executesLuaCommandAndFeedsSuggestionEngine() {
        val srcDir = tempFolder.newFolder("src_cmd")
        File(srcDir, "yantra-plugin.json").writeText(
            """
            {
              "yantra_plugin": 1,
              "id": "greet.pack",
              "name": "Greet Pack",
              "version": "1.0.0",
              "extensions": [
                {
                  "id": "greet_cmd",
                  "type": "command",
                  "title": "Greet",
                  "runtime": "lua",
                  "entry": "greet.lua",
                  "commandName": "greet",
                  "commandDescription": "Greets user",
                  "commandArgs": ["--loud", "--quiet"]
                }
              ]
            }
            """.trimIndent()
        )
        File(srcDir, "greet.lua").writeText("""print("hi:" .. (args[1] or "world"))""")

        val stateStore = PluginStateStore(File(tempFolder.root, "state.json"))
        val registry = PluginRegistry(tempFolder.newFolder("plugins"), null, stateStore)
        val importer = PluginPackageImporter(null, registry, tempFolder.newFolder("cache"))
        val importRes = importer.importFromDirectory(srcDir)
        assertTrue(importRes.errors.joinToString(), importRes.success)
        assertTrue(registry.setEnabled("greet.pack", true))

        val host = PluginCommandHost(registry, PluginPermissionGate(stateStore))
        assertTrue(host.hasCommand("greet"))

        val outputs = mutableListOf<String>()
        val bridge = object : PluginHostBridge {
            override fun printOutput(text: String, isError: Boolean) {
                outputs += text
            }
        }
        assertTrue(host.execute("greet", "greet --loud", bridge))
        assertEquals(listOf("hi:--loud"), outputs)

        val engine = SuggestionEngine(emptyMap()) { host.buildCompletionSpecs() }
        val completions = engine.complete(
            input = CompletionInput("greet --", cursor = 8),
            commands = host.commandNames(),
            aliases = emptyMap(),
            sources = object : SuggestionSources {
                override fun candidates(
                    source: CandidateSource,
                    context: CompletionContext
                ): List<CompletionCandidate> = emptyList()
            },
            primarySuggestionsEnabled = true,
            secondarySuggestionsEnabled = true
        )
        assertTrue(completions.any { it.displayText == "--loud" })
        assertTrue(completions.any { it.displayText == "--quiet" })
    }
}
