package cn.pixelstudio;

import cn.pixelstudio.review.ReviewWorkflow;
import cn.pixelstudio.review.ReviewWorkflow.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReviewWorkflowTest {
    private final Store store = mock(Store.class);
    private final OwnedVersions owned = mock(OwnedVersions.class);
    private final Events events = mock(Events.class);
    private final ReviewWorkflow flow = new ReviewWorkflow(store, owned, events);

    @Test void concurrentDecisionDoesNotNotify() {
        when(store.assignedStatus("r", 2)).thenReturn("IN_REVIEW");
        when(store.decidePending("r", 2, "APPROVED", "")).thenReturn(0);
        var error = assertThrows(Refused.class, () -> flow.decide("r", 2, true, ""));
        assertEquals(Failure.CONFLICT, error.reason);
        verifyNoInteractions(events);
    }

    @Test void rejectedRevisionCopiesOnlyAfterLink() {
        when(owned.load("c", 1, 2)).thenReturn(new Version("walk", "REJECTED", 1, 4, 10));
        when(store.insertRevision(1, "walk", 2, 4, 10)).thenReturn(3L);
        assertEquals(3, flow.revise("c", 1, 2));
        var order = inOrder(store);
        order.verify(store).lockAnimation(2);
        order.verify(store).linkRevision(3, 2);
        order.verify(store).copyAssets(3, 2);
    }

    @Test void submissionChecksOwnershipBeforeWritingAndPublishing() {
        when(store.countAssets(2)).thenReturn(1);
        when(store.eligible("c", 8)).thenReturn(true);
        when(store.submitDraft(1, 2, 8)).thenReturn(1);
        flow.submit("c", 1, 2, 8);
        var order = inOrder(owned, store, events);
        order.verify(owned).load("c", 1, 2);
        order.verify(store).submitDraft(1, 2, 8);
        order.verify(events).changed("c", Action.SUBMIT, 2);
    }
}
