package com.todokanai.composepracticenew.ui.model

import com.todokanai.composepracticenew.model.ListingRequest

data class ListingKey(val path: String, val generation: Long) {

    companion object {
        fun from(request: ListingRequest): ListingKey = ListingKey(request.path, request.generation)
    }
}
