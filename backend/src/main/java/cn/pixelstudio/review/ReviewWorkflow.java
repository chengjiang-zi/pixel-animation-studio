package cn.pixelstudio.review;

/** Command side of animation review. The caller provides a transaction. */
public final class ReviewWorkflow {
    public interface Store {
        void lockAnimation(long id);
        int countAssets(long id);
        boolean eligible(String owner, long reviewer);
        int submitDraft(long project, long id, long reviewer);
        String assignedStatus(String reviewer, long id);
        int decidePending(String reviewer, long id, String status, String note);
        int countRevisions(long id);
        long insertRevision(long project, String name, int revision, int frameCount, int fps);
        void linkRevision(long next, long id);
        void copyAssets(long next, long id);
    }

    public record Version(String name, String status, int revision, int frames, int fps) {}
    public interface OwnedVersions {
        Version load(String owner, long project, long id);
    }
    public enum Action { SUBMIT, APPROVE, REJECT }
    public interface Events {
        void changed(String actor, Action action, long id);
    }
    public enum Failure { INVALID, UNASSIGNED, CONFLICT }
    public static final class Refused extends RuntimeException {
        public final Failure reason;
        Refused(Failure reason, String message) {
            super(message);
            this.reason = reason;
        }
    }

    private final Store store;
    private final OwnedVersions owned;
    private final Events events;

    public ReviewWorkflow(Store store, OwnedVersions owned, Events events) {
        this.store = store;
        this.owned = owned;
        this.events = events;
    }

    public void submit(String owner, long project, long id, long reviewer) {
        owned.load(owner, project, id);
        store.lockAnimation(id);
        if (store.countAssets(id) == 0)
            throw new Refused(Failure.CONFLICT, "Animation must have frames");
        if (!store.eligible(owner, reviewer))
            throw new Refused(Failure.INVALID, "Invalid reviewer");
        if (store.submitDraft(project, id, reviewer) != 1)
            throw new Refused(Failure.CONFLICT, "Only drafts can be submitted");
        events.changed(owner, Action.SUBMIT, id);
    }

    public void decide(String reviewer, long id, boolean approve, String note) {
        var status = store.assignedStatus(reviewer, id);
        if (status == null) throw new Refused(Failure.UNASSIGNED, "Review not found");
        if (!approve && note.isBlank())
            throw new Refused(Failure.INVALID, "Rejection requires feedback");
        if (!status.equals("IN_REVIEW") ||
            store.decidePending(reviewer, id, approve ? "APPROVED" : "REJECTED", note) != 1)
            throw new Refused(Failure.CONFLICT, "Review already decided");
        events.changed(reviewer, approve ? Action.APPROVE : Action.REJECT, id);
    }

    public long revise(String owner, long project, long id) {
        var previous = owned.load(owner, project, id);
        store.lockAnimation(id);
        if (!previous.status().equals("APPROVED") && !previous.status().equals("REJECTED"))
            throw new Refused(Failure.CONFLICT, "Only reviewed animations can be revised");
        if (store.countRevisions(id) > 0)
            throw new Refused(Failure.CONFLICT, "Revision already exists");
        long next = store.insertRevision(project, previous.name(), previous.revision() + 1,
            previous.frames(), previous.fps());
        store.linkRevision(next, id);
        store.copyAssets(next, id);
        return next;
    }
}
