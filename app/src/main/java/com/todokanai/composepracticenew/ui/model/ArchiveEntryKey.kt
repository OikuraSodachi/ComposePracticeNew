package com.todokanai.composepracticenew.ui.model

import com.todokanai.composepracticenew.model.ArchiveEntryKey as DomainArchiveEntryKey

sealed interface ArchiveEntryKey {

    fun toDomain(): DomainArchiveEntryKey

    data class Item(val index: Int) : ArchiveEntryKey {
        override fun toDomain() = DomainArchiveEntryKey.Item(index)
    }

    data class Folder(val name: String) : ArchiveEntryKey {
        override fun toDomain() = DomainArchiveEntryKey.Folder(name)
    }

    data class UnsafePath(val index: Int) : ArchiveEntryKey {
        override fun toDomain() = DomainArchiveEntryKey.UnsafePath(index)
    }

    companion object {
        fun from(domain: DomainArchiveEntryKey): ArchiveEntryKey = when (domain) {
            is DomainArchiveEntryKey.Item -> Item(domain.index)
            is DomainArchiveEntryKey.Folder -> Folder(domain.name)
            is DomainArchiveEntryKey.UnsafePath -> UnsafePath(domain.index)
        }
    }
}
