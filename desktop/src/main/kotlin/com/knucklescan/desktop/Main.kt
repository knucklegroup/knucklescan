package com.knucklescan.desktop

import com.knucklescan.scanner.intel.WordChange
import java.io.File

// knucklescan desktop: search, classify, summarize, diff, merge, split, serve.
fun main(args: Array<String>) {
    if (args.isEmpty()) return usage()
    try {
        when (args[0]) {
            "search" -> {
                require(args.size >= 3) { "search <dir> <query>" }
                val hits = search(indexDir(File(args[1])), args.drop(2).joinToString(" "))
                hits.forEach { println(it.file.name) }
                System.err.println("${hits.size} matches")
            }
            "classify" -> {
                require(args.size == 2) { "classify <pdf>" }
                val (type, receipt) = classify(File(args[1]))
                println("type=$type vendor=${receipt.vendor} total=${receipt.total} date=${receipt.date}")
            }
            "summarize" -> {
                require(args.size == 2) { "summarize <pdf>" }
                summarizeDoc(File(args[1])).forEach { println("• $it") }
            }
            "diff" -> {
                require(args.size == 3) { "diff <a.pdf> <b.pdf>" }
                var added = 0
                var removed = 0
                for (change in diffDocs(File(args[1]), File(args[2]))) {
                    when (change) {
                        is WordChange.Same -> print("${change.word} ")
                        is WordChange.Added -> {
                            added++
                            print("[+${change.word}] ")
                        }
                        is WordChange.Removed -> {
                            removed++
                            print("[-${change.word}] ")
                        }
                    }
                }
                println()
                System.err.println("+$added -$removed words")
            }
            "merge" -> {
                require(args.size >= 4) { "merge <out.pdf> <in1.pdf> <in2.pdf> …" }
                mergePdfs(args.drop(2).map { File(it) }, File(args[1]))
                println("wrote ${args[1]}")
            }
            "split" -> {
                require(args.size == 4) { "split <pdf> <ranges, e.g. 1-3,5> <out-prefix>" }
                splitPdf(File(args[1]), args[2], args[3]).forEach { println("wrote ${it.path}") }
            }
            "serve" -> {
                require(args.size >= 2) { "serve <dir> [port]" }
                serve(File(args[1]), args.getOrNull(2)?.toIntOrNull() ?: 8042)
            }
            else -> usage()
        }
    } catch (e: Exception) {
        System.err.println("error: ${e.message}")
        usage()
    }
}

private fun usage() {
    System.err.println("usage: search|classify|summarize|diff|merge|split|serve …")
}
