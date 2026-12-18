package com.todokanai.composepracticenew.repository

import java.text.Normalizer

internal fun caseAndNormalizationInsensitiveKey(name: String): String =
    Normalizer.normalize(Normalizer.normalize(name, Normalizer.Form.NFD).uppercase().lowercase(), Normalizer.Form.NFD)
