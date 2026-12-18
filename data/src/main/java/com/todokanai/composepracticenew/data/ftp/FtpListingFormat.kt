package com.todokanai.composepracticenew.data.ftp

import org.apache.commons.net.ftp.FTPCmd
import org.apache.commons.net.ftp.FTPFile
import org.apache.commons.net.ftp.FTPFileEntryParser
import org.apache.commons.net.ftp.parser.DefaultFTPFileEntryParserFactory
import org.apache.commons.net.ftp.parser.ParserInitializationException
import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.Charset
import java.util.Locale

internal object FtpListingFormat {

    fun usesMlsd(client: FtpCommandClient): Boolean = client.hasFeature(FTPCmd.MLST)

    fun isReadable(client: SessionFtpClient): Boolean {
        if (usesMlsd(client)) return true
        if (!FtpReplyRules.isSystemTypeReply(client.syst())) return false
        return hasParserFor(client.systemType)
    }

    fun mlsdFacts(file: FTPFile): Map<String, String> =
        file.rawListing?.substringBefore(' ')?.split(';').orEmpty()
            .filter { '=' in it }
            .associate { it.substringBefore('=').lowercase(Locale.ROOT) to it.substringAfter('=') }

    fun readLines(stream: InputStream, encoding: String, parser: FTPFileEntryParser): List<String> {
        val reader = BufferedReader(InputStreamReader(stream, Charset.forName(encoding)))
        return parser.preParse(generateSequence { parser.readNextEntry(reader) }.toMutableList())
    }

    fun parsedEntry(parser: FTPFileEntryParser, line: String): FTPFile? = try {
        parser.parseFTPEntry(line)
    } catch (e: NumberFormatException) {
        null
    } catch (e: IndexOutOfBoundsException) {
        null
    }

    fun isEntryName(name: String): Boolean = name.isNotEmpty() && '/' !in name && name != "." && name != ".."

    fun isDecodedName(name: String): Boolean = UNDECODABLE_MARK !in name

    fun isMlsdSelfOrParent(facts: Map<String, String>): Boolean = facts[FACT_TYPE]?.lowercase(Locale.ROOT) in SELF_OR_PARENT_TYPES

    fun mlsdIdentity(facts: Map<String, String>): String? = facts[FACT_UNIQUE]?.takeIf { it.isNotEmpty() }

    private fun hasParserFor(systemType: String): Boolean =
        try {
            parserFor(systemType)
            true
        } catch (e: ParserInitializationException) {
            false
        }

    fun listParser(client: FtpCommandClient): FTPFileEntryParser = parserFor(client.getSystemType())

    private fun parserFor(systemType: String): FTPFileEntryParser = DefaultFTPFileEntryParserFactory().createFileEntryParser(systemType)

    private const val FACT_TYPE = "type"
    private const val FACT_UNIQUE = "unique"
    private val SELF_OR_PARENT_TYPES = setOf("cdir", "pdir")
    private const val UNDECODABLE_MARK = '�'
}
