package com.todokanai.composepracticenew.data.ftp

/** FTP 원격 경로를 식별하는 URI 스킴 접두사. 경로 형식 규칙이 이 파일 밖으로 흩어지지 않도록 공개하지 않는다. */
private const val FTP_SCHEME = "ftp://"

internal fun isFtpUri(path: String): Boolean = path.startsWith(FTP_SCHEME)

internal fun ftpUriOf(location: String): String = FTP_SCHEME + location.removePrefix(FTP_SCHEME)

internal fun ftpServerOf(address: String): String = address.removePrefix(FTP_SCHEME)

internal fun extractFtpPath(path: String): String {
    val withoutScheme = path.removePrefix(FTP_SCHEME)
    val slashIndex = withoutScheme.indexOf('/')
    return if (slashIndex == -1) "/" else withoutScheme.substring(slashIndex)
}

internal fun childFtpUriPrefix(dirPath: String): String = dirPath.trimEnd('/') + "/"

internal fun isRemoteAncestorOf(ancestorPath: String, path: String): Boolean = path.startsWith(childFtpUriPrefix(ancestorPath))

internal fun childFtpUri(dirPath: String, name: String): String = childFtpUriPrefix(dirPath) + name

/**
 * ftp:// 형식 경로의 부모 경로를 구한다. 서버 루트(ftp://host)의 부모는 없다.
 * @param path ftp:// 형식의 경로
 * @return 부모의 ftp:// 경로. 서버 루트이면 null
 */
internal fun parentFtpUri(path: String): String? {
    val withoutScheme = path.removePrefix(FTP_SCHEME)
    return if (!withoutScheme.contains('/')) null else FTP_SCHEME + withoutScheme.substringBeforeLast('/')
}

/**
 * ftp:// 형식의 항목 경로와 같은 디렉터리에 있는 다른 이름의 경로를 만든다.
 * @param path 기준 항목의 ftp:// 경로. 서버 루트가 아닌 항목이어야 한다(목록이 준 항목은 모두 부모가 있다)
 * @param name 같은 디렉터리 안의 이름
 * @return 그 이름의 ftp:// 경로
 */
internal fun siblingFtpUri(path: String, name: String): String {
    val parent = requireNotNull(parentFtpUri(path)) { "서버 루트는 같은 디렉터리의 다른 이름을 갖지 않는다: $path" }
    return childFtpUri(parent, name)
}

/**
 * FTP 경로의 상위 디렉터리 경로를 구한다. 루트의 상위는 루트다.
 * @param ftpPath /로 시작하는 FTP 경로
 */
internal fun parentFtpPath(ftpPath: String): String = ftpPath.trimEnd('/').substringBeforeLast('/', "").ifEmpty { "/" }

internal fun relativeRemotePath(entryPath: String, rootPath: String): String = entryPath.removePrefix(rootPath).trimStart('/')
