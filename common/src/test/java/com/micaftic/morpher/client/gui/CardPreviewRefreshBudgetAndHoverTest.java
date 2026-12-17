package com.micaftic.morpher.client.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CardPreviewRefreshBudgetAndHoverTest {

    @Test
    void hoveredOrSelectedPriorityAlwaysRefreshesWithinFrame() {
        CardPreviewRefreshBudget budget = new CardPreviewRefreshBudget();
        budget.beginFrame(System.nanoTime(), 12, 500_000L);
        for (int i = 0; i < 4; i++) {
            assertTrue(budget.mayRefreshDirty(i, false, 12));
            budget.recordRefresh(i, 200_000L);
        }
        assertFalse(budget.mayRefreshDirty(5, false, 12));
        assertTrue(budget.mayRefreshDirty(9, true, 12));
    }

    @Test
    void smallDirtyCountBypassesCursorWindow() {
        CardPreviewRefreshBudget budget = new CardPreviewRefreshBudget();
        budget.beginFrame(System.nanoTime(), 12, 0L);
        assertTrue(budget.mayRefreshDirty(11, false, 2));
    }

    @Test
    void hoverGateSuppressesCursorSweepAndFiresAfterDwell() {
        LazyCardHoverGate gate = new LazyCardHoverGate();
        assertFalse(gate.shouldTriggerLoad("alice", 1_000L));
        assertFalse(gate.shouldTriggerLoad("alice", 1_200L));
        assertTrue(gate.shouldTriggerLoad("alice", 1_250L));
        assertFalse(gate.shouldTriggerLoad("bob", 1_300L));
        gate.reset();
        assertFalse(gate.shouldTriggerLoad("alice", 1_400L));
    }
}
