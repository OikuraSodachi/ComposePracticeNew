package com.todokanai.composepracticenew.data.progress

sealed interface TransferTotal {

    data class Known(val bytes: Long) : TransferTotal {
        init {
            require(bytes >= 0) { "전체 크기는 0 이상이어야 한다: $bytes" }
        }
    }

    data class Partial(val knownBytes: Long, val unknownFileCount: Int) : TransferTotal {
        init {
            require(knownBytes >= 0) { "크기를 아는 부분의 합은 0 이상이어야 한다: $knownBytes" }
            require(unknownFileCount >= 1) { "크기를 모르는 파일이 없으면 Known이다: $unknownFileCount" }
        }
    }

    companion object {
        fun of(knownBytes: Long, unknownFileCount: Int): TransferTotal =
            if (unknownFileCount == 0) Known(knownBytes) else Partial(knownBytes, unknownFileCount)
    }
}
