package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.ArchivePasswordPrompt

/**
 * 암호화된 압축 파일을 읽는 구현이 비밀번호를 묻는 통로. 구현은 비밀번호가 필요할 때만, 압축 파일마다 한 번 묻고,
 * 틀리면 그 이유([ArchivePasswordPrompt])와 함께 다시 묻는다. 출력을 만드는 작업은 그 비밀번호로 출력을 쓰기 전에 비밀번호가 맞는지 확인한다.
 * 답을 기다리는 동안 작업이 멈춘다. 사용자가 작업을 취소했거나 답이 오지 않으면 CancellationException을 던지며, 구현은 그것을 잡지 않고 전파한다.
 */
fun interface ArchivePasswordProvider {
    /**
     * [archiveName]의 비밀번호를 받는다.
     * @param archiveName 비밀번호가 필요한 압축 파일의 이름
     * @param prompt 묻는 이유(처음·틀림·틀렸거나 손상)
     * @return 입력한 비밀번호(비어 있지 않다)
     */
    suspend fun passwordFor(archiveName: String, prompt: ArchivePasswordPrompt): String
}
