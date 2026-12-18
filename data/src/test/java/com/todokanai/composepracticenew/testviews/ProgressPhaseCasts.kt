package com.todokanai.composepracticenew.testviews

import com.todokanai.composepracticenew.model.ByteAmount
import com.todokanai.composepracticenew.model.ProgressPhase
import org.junit.Assert.fail

fun ProgressPhase.asBytes(): ProgressPhase.Bytes = this as? ProgressPhase.Bytes ?: fail("Bytes여야 하지만 $this").let { error("unreachable") }

fun ProgressPhase.asCounted(): ProgressPhase.Counted = this as? ProgressPhase.Counted ?: fail("Counted여야 하지만 $this").let { error("unreachable") }

fun ProgressPhase.asKnown(): ByteAmount.Known = asBytes().amount as? ByteAmount.Known ?: fail("Known이어야 하지만 $this").let { error("unreachable") }

fun ProgressPhase.asPartlyUnknown(): ByteAmount.PartlyUnknown = asBytes().amount as? ByteAmount.PartlyUnknown ?: fail("PartlyUnknown이어야 하지만 $this").let { error("unreachable") }
