package com.todokanai.composepracticenew.data.ftp

/** 경로 형식 규칙이 이 파일 밖으로 흩어지지 않도록 공개하지 않는다. */
private const val FTP_SCHEME = "ftp://"

/**
 * FTP 구현 안의 원격 경로. domain이 넘긴 String 경로는 FTP 구현에 들어오는 곳(`FtpFileSystem`·`FtpRepositoryImpl`·`FtpRootNavigator`)에서 한 번만 바꾼다 —
 * 서버에 보내는 경로([serverPath])와 섞이지 않도록.
 */
@JvmInline
internal value class FtpUri(val value: String) {
    init {
        require(isFtpUri(value)) { "ftp:// 형식이 아닌 원격 경로: $value" }
    }

    val serverPath: String
        get() {
            val withoutScheme = value.removePrefix(FTP_SCHEME)
            val slashIndex = withoutScheme.indexOf('/')
            return if (slashIndex == -1) "/" else withoutScheme.substring(slashIndex)
        }

    val childPrefix: String get() = childPathPrefix(value)

    val parent: FtpUri?
        get() {
            val withoutScheme = value.removePrefix(FTP_SCHEME)
            return if (!withoutScheme.contains('/')) null else FtpUri(FTP_SCHEME + withoutScheme.substringBeforeLast('/'))
        }

    fun child(name: String): FtpUri = FtpUri(childPrefix + name)

    /** 목록이 준 항목은 모두 부모가 있어 서버 루트로 부르지 않는다. */
    fun sibling(name: String): FtpUri {
        val parent = requireNotNull(parent) { "서버 루트는 같은 디렉터리의 다른 이름을 갖지 않는다: $value" }
        return parent.child(name)
    }

    fun relativeTo(root: FtpUri): String = value.removePrefix(root.value).trimStart('/')

    // 문자열 템플릿·실패 메시지에 감싼 형태가 아니라 경로가 보이도록
    override fun toString(): String = value

    companion object {
        fun of(location: String): FtpUri = FtpUri(FTP_SCHEME + location.removePrefix(FTP_SCHEME))
    }
}

internal fun isFtpUri(path: String): Boolean = path.startsWith(FTP_SCHEME)

internal fun ftpServerOf(address: String): String = address.removePrefix(FTP_SCHEME)

internal fun isRemoteAncestorOf(ancestorPath: String, path: String): Boolean = path.startsWith(childPathPrefix(ancestorPath))

internal fun parentFtpPath(ftpPath: String): String = ftpPath.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }

private fun childPathPrefix(dirPath: String): String = dirPath.trimEnd('/') + "/"
