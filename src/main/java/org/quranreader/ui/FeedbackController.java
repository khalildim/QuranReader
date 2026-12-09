package org.quranreader.ui;

import java.util.concurrent.*;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.property.*;
import javafx.util.Duration;
import org.quranreader.data.Store;
import org.quranreader.net.FeedbackClient;

/** Application-scoped submission state survives language changes and tab rebuilds. */
public final class FeedbackController implements AutoCloseable {
    private final Store store;
    private final FeedbackClient client;
    private final ExecutorService executor;
    private final StringProperty draft = new SimpleStringProperty();
    private final StringProperty status = new SimpleStringProperty();
    private final BooleanProperty sending = new SimpleBooleanProperty();
    private final PauseTransition save = new PauseTransition(Duration.millis(400));
    private Future<?> request;
    private boolean closed;

    public FeedbackController(Store store, FeedbackClient client, ExecutorService executor) {
        this.store = store; this.client = client; this.executor = executor;
        draft.set(store.getPreference("suggestionDraft", ""));
        status.set(client.configured() ? "suggestionDirectDraft" : "suggestionUnavailable");
        save.setOnFinished(e -> flush());
        draft.addListener((o, old, value) -> save.playFromStart());
    }
    public StringProperty draftProperty() { return draft; }
    public ReadOnlyStringProperty statusProperty() { return status; }
    public ReadOnlyBooleanProperty sendingProperty() { return sending; }
    public boolean configured() { return client.configured(); }
    public void submit() {
        if (closed || sending.get() || !configured() || draft.get().isBlank()) return;
        long previous;
        try { previous = Long.parseLong(store.getPreference("suggestionLastSent", "0")); }
        catch (NumberFormatException ignored) { previous = 0; }
        if (System.currentTimeMillis() - previous < 30_000) { status.set("suggestionRateLimit"); return; }
        flush();
        String submitted = draft.get();
        sending.set(true); status.set("suggestionSending");
        request = executor.submit(() -> {
            String result;
            try { client.submit(submitted); result = "suggestionSent"; }
            catch (FeedbackClient.RateLimitException e) { result = "suggestionRateLimit"; }
            catch (Exception e) { result = "suggestionSendError"; }
            String outcome = result;
            Platform.runLater(() -> {
                if (closed) return;
                sending.set(false);
                if (outcome.equals("suggestionSent")) {
                    store.setPreference("suggestionLastSent", Long.toString(System.currentTimeMillis()));
                    if (draft.get().equals(submitted)) { draft.set(""); flush(); }
                }
                status.set(outcome);
            });
        });
    }
    public void flush() { save.stop(); if (!closed) store.setPreference("suggestionDraft", draft.get()); }
    @Override public void close() {
        flush(); closed = true;
        if (request != null) request.cancel(true);
    }
}
