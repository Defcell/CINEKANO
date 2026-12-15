package de.aniworld.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Toast;

import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoSession;

import java.util.ArrayList;
import java.util.List;

/** Displays normal website dialogs and returns file choices to the visible Gecko session. */
final class GeckoPrompts implements GeckoSession.PromptDelegate {
    private static final int FIRST_FILE_REQUEST = 0x3700;
    private static final int LAST_FILE_REQUEST = 0x37ff;

    private final Activity activity;
    private Pending active;
    private GeckoSession visibleSession;
    private int nextFileRequest = FIRST_FILE_REQUEST;
    private boolean checkSession;
    private boolean closed;

    GeckoPrompts(Activity activity) {
        this.activity = activity;
    }

    void setActiveSession(GeckoSession session) {
        checkSession = true;
        visibleSession = session;
        if (active != null && active.session != session) {
            dismiss(active);
        }
    }

    @Override
    public GeckoResult<PromptResponse> onAlertPrompt(GeckoSession session, AlertPrompt prompt) {
        Pending pending = begin(session, prompt);
        if (pending == null) {
            return GeckoResult.fromValue(prompt.dismiss());
        }
        show(pending, new AlertDialog.Builder(activity)
                .setTitle(prompt.title)
                .setMessage(prompt.message)
                .setPositiveButton(android.R.string.ok, (dialog, button) -> dismiss(pending)));
        return pending.result;
    }

    @Override
    public GeckoResult<PromptResponse> onButtonPrompt(GeckoSession session, ButtonPrompt prompt) {
        Pending pending = begin(session, prompt);
        if (pending == null) {
            return GeckoResult.fromValue(prompt.dismiss());
        }
        show(pending, new AlertDialog.Builder(activity)
                .setTitle(prompt.title)
                .setMessage(prompt.message)
                .setPositiveButton(android.R.string.ok, (dialog, button) ->
                        complete(pending, () -> prompt.confirm(ButtonPrompt.Type.POSITIVE)))
                .setNegativeButton(android.R.string.cancel, (dialog, button) ->
                        complete(pending, () -> prompt.confirm(ButtonPrompt.Type.NEGATIVE))));
        return pending.result;
    }

    @Override
    public GeckoResult<PromptResponse> onTextPrompt(GeckoSession session, TextPrompt prompt) {
        Pending pending = begin(session, prompt);
        if (pending == null) {
            return GeckoResult.fromValue(prompt.dismiss());
        }
        EditText input = new EditText(activity);
        input.setSingleLine(true);
        input.setText(prompt.defaultValue);
        input.setSelectAllOnFocus(true);
        show(pending, new AlertDialog.Builder(activity)
                .setTitle(prompt.title)
                .setMessage(prompt.message)
                .setView(input)
                .setPositiveButton(android.R.string.ok, (dialog, button) ->
                        complete(pending, () -> prompt.confirm(input.getText().toString())))
                .setNegativeButton(android.R.string.cancel, (dialog, button) -> dismiss(pending)));
        input.requestFocus();
        return pending.result;
    }

    @Override
    public GeckoResult<PromptResponse> onChoicePrompt(GeckoSession session, ChoicePrompt prompt) {
        Pending pending = begin(session, prompt);
        if (pending == null) {
            return GeckoResult.fromValue(prompt.dismiss());
        }
        List<ChoicePrompt.Choice> choices = new ArrayList<>();
        flattenChoices(prompt.choices, choices);
        boolean multiple = prompt.type == ChoicePrompt.Type.MULTIPLE;
        ListView list = new ListView(activity);
        int layout = multiple ? android.R.layout.simple_list_item_multiple_choice
                : android.R.layout.simple_list_item_single_choice;
        List<String> labels = new ArrayList<>();
        for (ChoicePrompt.Choice choice : choices) {
            labels.add(choice.label);
        }
        list.setAdapter(new ArrayAdapter<String>(activity, layout, labels) {
            @Override
            public boolean areAllItemsEnabled() {
                return false;
            }

            @Override
            public boolean isEnabled(int position) {
                ChoicePrompt.Choice choice = choices.get(position);
                return !choice.disabled && !choice.separator && choice.items == null;
            }
        });
        list.setChoiceMode(multiple ? ListView.CHOICE_MODE_MULTIPLE : ListView.CHOICE_MODE_SINGLE);
        for (int index = 0; index < choices.size(); index++) {
            list.setItemChecked(index, choices.get(index).selected);
        }
        list.setOnItemClickListener((parent, view, position, id) -> {
            if (!multiple) {
                complete(pending, () -> prompt.confirm(choices.get(position)));
            }
        });
        AlertDialog.Builder builder = new AlertDialog.Builder(activity)
                .setTitle(prompt.title)
                .setView(list)
                .setNegativeButton(android.R.string.cancel, (dialog, button) -> dismiss(pending));
        if (multiple) {
            builder.setPositiveButton(android.R.string.ok, (dialog, button) -> {
                List<String> selected = new ArrayList<>();
                for (int index = 0; index < choices.size(); index++) {
                    if (list.isItemChecked(index) && choices.get(index).items == null) {
                        selected.add(choices.get(index).id);
                    }
                }
                complete(pending, () -> prompt.confirm(selected.toArray(new String[0])));
            });
        }
        show(pending, builder);
        return pending.result;
    }

    private static void flattenChoices(ChoicePrompt.Choice[] items, List<ChoicePrompt.Choice> output) {
        for (ChoicePrompt.Choice choice : items) {
            output.add(choice);
            if (choice.items != null) {
                flattenChoices(choice.items, output);
            }
        }
    }

    @Override
    public GeckoResult<PromptResponse> onFilePrompt(GeckoSession session, FilePrompt prompt) {
        Pending pending = begin(session, prompt);
        if (pending == null) {
            return GeckoResult.fromValue(prompt.dismiss());
        }
        pending.requestCode = nextFileRequest;
        nextFileRequest = nextFileRequest == LAST_FILE_REQUEST ? FIRST_FILE_REQUEST
                : nextFileRequest + 1;
        try {
            activity.startActivityForResult(filePicker(prompt), pending.requestCode);
        } catch (ActivityNotFoundException error) {
            dismiss(pending);
            Toast.makeText(activity, R.string.file_chooser_unavailable, Toast.LENGTH_SHORT).show();
        }
        return pending.result;
    }

    boolean onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode < FIRST_FILE_REQUEST || requestCode > LAST_FILE_REQUEST) {
            return false;
        }
        Pending pending = active;
        if (pending == null || requestCode != pending.requestCode
                || !(pending.prompt instanceof FilePrompt)) {
            return true;
        }
        FilePrompt prompt = (FilePrompt) pending.prompt;
        List<Uri> files = new ArrayList<>();
        if (resultCode == Activity.RESULT_OK && data != null) {
            ClipData clips = data.getClipData();
            if (clips != null && prompt.type == FilePrompt.Type.MULTIPLE) {
                for (int i = 0; i < clips.getItemCount(); i++) {
                    addContentUri(files, clips.getItemAt(i).getUri());
                }
            }
            if (files.isEmpty()) {
                addContentUri(files, data.getData());
            }
            if (files.isEmpty() && clips != null && clips.getItemCount() > 0) {
                addContentUri(files, clips.getItemAt(0).getUri());
            }
        }
        if (files.isEmpty()) {
            dismiss(pending);
        } else {
            complete(pending, () -> prompt.confirm(activity.getApplicationContext(),
                    files.toArray(new Uri[0])));
        }
        return true;
    }

    void close() {
        closed = true;
        visibleSession = null;
        if (active != null) {
            dismiss(active);
        }
    }

    private Pending begin(GeckoSession session, BasePrompt prompt) {
        if (closed || activity.isFinishing() || activity.isDestroyed() || active != null
                || (checkSession && session != visibleSession)) {
            return null;
        }
        Pending pending = new Pending(session, prompt);
        active = pending;
        prompt.setDelegate(new PromptInstanceDelegate() {
            @Override
            public void onPromptDismiss(BasePrompt dismissed) {
                dismiss(pending);
            }
        });
        return pending;
    }

    private void show(Pending pending, AlertDialog.Builder builder) {
        pending.dialog = builder.create();
        pending.dialog.setOnDismissListener(dialog -> dismiss(pending));
        pending.dialog.show();
    }

    private void dismiss(Pending pending) {
        complete(pending, pending.prompt::dismiss);
    }

    private void complete(Pending pending, Response response) {
        if (active != pending) {
            return;
        }
        active = null;
        pending.prompt.setDelegate(null);
        if (pending.dialog != null) {
            pending.dialog.dismiss();
        }
        if (pending.prompt.isComplete()) {
            pending.result.completeExceptionally(new IllegalStateException("Prompt already completed"));
            return;
        }
        PromptResponse answer;
        try {
            answer = response.get();
        } catch (IllegalArgumentException | SecurityException error) {
            answer = pending.prompt.dismiss();
        }
        pending.result.complete(answer);
    }

    private static Intent filePicker(FilePrompt prompt) {
        if (prompt.type == FilePrompt.Type.FOLDER) {
            return new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        }
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        String[] types = prompt.mimeTypes;
        if (types != null && types.length == 1) {
            intent.setType(types[0]);
        } else {
            intent.setType("*/*");
            if (types != null && types.length > 1) {
                intent.putExtra(Intent.EXTRA_MIME_TYPES, types);
            }
        }
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, prompt.type == FilePrompt.Type.MULTIPLE);
        return intent;
    }

    private static void addContentUri(List<Uri> files, Uri uri) {
        if (uri != null && "content".equals(uri.getScheme())) {
            files.add(uri);
        }
    }

    private interface Response {
        PromptResponse get();
    }

    private static final class Pending {
        final GeckoSession session;
        final BasePrompt prompt;
        final GeckoResult<PromptResponse> result = new GeckoResult<>();
        AlertDialog dialog;
        int requestCode = -1;

        Pending(GeckoSession session, BasePrompt prompt) {
            this.session = session;
            this.prompt = prompt;
        }
    }
}
