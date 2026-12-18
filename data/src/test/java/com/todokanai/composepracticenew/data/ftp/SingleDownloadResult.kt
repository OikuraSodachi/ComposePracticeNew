package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.IoResult

internal fun IoResult<Unit>.singleItemResult(): IoResult<Unit> =
    if (this is IoResult.PartiallyFailed && failures.size == 1) IoResult.ItemFailed(failures.single().reason) else this
