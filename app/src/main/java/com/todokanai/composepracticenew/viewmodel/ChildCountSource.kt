package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.ui.model.ChildCountInfo
import com.todokanai.composepracticenew.ui.model.FileHolderItem
import kotlinx.coroutines.flow.Flow

interface ChildCountSource {

    /**
     * [directory]의 지금 알고 있는 표시 상태를 돌려준다. 세지 않는다.
     * @return 다 셌으면 그 결과, 아니면 [ChildCountInfo.Loading]
     */
    fun currentOf(directory: FileHolderItem): ChildCountInfo

    /**
     * [directory]의 하위 항목 수를 내보낸다. 이 조회 결과에서 이미 셌으면 그 결과를, 아니면 세어 결과를 한 번 내보낸다.
     * @return 표시 상태를 한 번 내보내는 Flow
     */
    fun countOf(directory: FileHolderItem): Flow<ChildCountInfo>
}
