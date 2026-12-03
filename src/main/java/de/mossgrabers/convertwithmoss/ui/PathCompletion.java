// Written by Jürgen Moßgraber - mossgrabers.de
// (c) 2019-2026
// Licensed under LGPLv3 - http://www.gnu.org/licenses/lgpl-3.0.txt

package de.mossgrabers.convertwithmoss.ui;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

import javafx.geometry.Rectangle2D;
import javafx.geometry.VPos;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import javafx.scene.control.skin.TextFieldSkin;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.Text;


/**
 * Completes the path in the editor of an editable combo box with the folders (and optionally the
 * files) which exist on the disk:
 *
 * <ul>
 * <li>While typing, the rest of the name of the first matching folder is shown dimmed behind the
 * cursor.</li>
 * <li>Cursor Right at the end of the text takes over that completion. If the last part of the path
 * already is a complete folder, its first sub-folder is appended instead.</li>
 * <li>Cursor Up/Down replace the last part of the path with the previous/next entry of its folder.
 * The history of the combo box is still available in its drop-down list (Alt+Down or F4), in which
 * Cursor Up/Down work as before.</li>
 * </ul>
 *
 * <p>
 * Hidden folders and files as well as the ones whose names start with a dot are not offered.
 * Folders come first in alphabetical order, followed by the files, if requested.
 * </p>
 *
 * @author Jürgen Moßgraber
 */
public class PathCompletion
{
    private static final String    STYLE_CLASS    = "path-completion";

    private final ComboBox<String> comboBox;
    private final TextField        editor;
    private final BooleanSupplier  includeFiles;
    private final Text             completionText = new Text ();

    private String                 cachedFolder   = null;
    private boolean                cachedIncludesFiles;
    private List<String>           cachedEntries  = Collections.emptyList ();


    /**
     * Add the path completion to the given combo box. The returned instance does not need to be
     * kept, since the listeners which it registers at the combo box keep it alive as long as the
     * combo box exists.
     *
     * @param comboBox The editable combo box which contains a path
     * @param includeFiles Returns true if files should be offered as well, otherwise only folders
     * @return The path completion which is installed at the combo box
     */
    public static PathCompletion install (final ComboBox<String> comboBox, final BooleanSupplier includeFiles)
    {
        return new PathCompletion (comboBox, includeFiles);
    }


    /**
     * Constructor.
     *
     * @param comboBox The editable combo box which contains a path
     * @param includeFiles Returns true if files should be offered as well, otherwise only folders
     */
    private PathCompletion (final ComboBox<String> comboBox, final BooleanSupplier includeFiles)
    {
        this.comboBox = comboBox;
        this.editor = comboBox.getEditor ();
        this.includeFiles = includeFiles;

        this.completionText.getStyleClass ().add (STYLE_CLASS);
        this.completionText.setTextOrigin (VPos.BASELINE);
        this.editor.setSkin (new CompletionSkin (this.editor, this.completionText));

        // The key events reach the combo box first, whose skin dispatches a copy of each of them to
        // the editor, again through the combo box. A filter on the combo box would therefore see
        // every key twice, the one on the editor sees it exactly once. Consuming the copy consumes
        // the original as well, so Cursor Up/Down do not step through the history items
        this.editor.addEventFilter (KeyEvent.KEY_PRESSED, this::handleKey);

        this.editor.textProperty ().addListener ((_, _, _) -> this.updateCompletion ());
        this.editor.caretPositionProperty ().addListener ((_, _, _) -> this.updateCompletion ());
        this.editor.anchorProperty ().addListener ((_, _, _) -> this.updateCompletion ());
        comboBox.showingProperty ().addListener ((_, _, _) -> this.updateCompletion ());
        comboBox.focusedProperty ().addListener ((_, _, isFocused) -> {
            // Folders might have been added or removed in the meantime
            if (isFocused.booleanValue ())
                this.cachedFolder = null;
            this.updateCompletion ();
        });
    }


    /**
     * Handle the cursor keys.
     *
     * @param event The key event
     */
    private void handleKey (final KeyEvent event)
    {
        if (this.comboBox.isShowing () || event.isShiftDown () || event.isControlDown () || event.isAltDown () || event.isMetaDown () || event.isShortcutDown ())
            return;

        final String text = this.editor.getText ();
        if (text == null)
            return;

        final Optional<String> newText;
        final KeyCode code = event.getCode ();
        switch (code)
        {
            case RIGHT:
                if (!this.isCursorAtEnd ())
                    return;
                newText = this.completeName (text).or (() -> this.appendFirstEntry (text));
                break;

            case UP, DOWN:
                newText = this.stepEntry (text, code == KeyCode.DOWN);
                break;

            default:
                return;
        }

        if (newText.isEmpty ())
            return;
        event.consume ();
        final String path = newText.get ();
        if (path.equals (text))
            return;
        this.editor.setText (path);
        this.editor.end ();
    }


    /**
     * Shows the possible completion of the last part of the path behind the cursor.
     */
    private void updateCompletion ()
    {
        String completion = "";
        final String text = this.editor.getText ();
        if (text != null && this.comboBox.isFocused () && !this.comboBox.isShowing () && this.isCursorAtEnd ())
        {
            final Optional<String> completedPath = this.completeName (text);
            if (completedPath.isPresent () && completedPath.get ().length () > text.length ())
                completion = completedPath.get ().substring (text.length ());
        }

        if (completion.equals (this.completionText.getText ()))
            return;
        this.completionText.setText (completion);
        this.editor.requestLayout ();
    }


    /**
     * Test if the cursor is at the end of the text and nothing is selected.
     *
     * @return True if the cursor is at the end
     */
    private boolean isCursorAtEnd ()
    {
        final int length = this.editor.getLength ();
        return this.editor.getCaretPosition () == length && this.editor.getAnchor () == length;
    }


    /**
     * Complete the last part of the path to the first entry of its folder which starts with it,
     * ignoring the case.
     *
     * @param text The path
     * @return The completed path, empty if the last part is empty, already a complete entry or no
     *         entry starts with it
     */
    private Optional<String> completeName (final String text)
    {
        final int separatorIndex = getLastSeparatorIndex (text);
        final String name = text.substring (separatorIndex + 1);
        if (name.isEmpty ())
            return Optional.empty ();

        final String folder = text.substring (0, separatorIndex + 1);
        final List<String> entries = this.getEntries (folder);
        if (indexOfIgnoreCase (entries, name) >= 0)
            return Optional.empty ();
        for (final String entry: entries)
            if (entry.regionMatches (true, 0, name, 0, name.length ()))
                return Optional.of (folder + entry);
        return Optional.empty ();
    }


    /**
     * Append the first entry of the folder to the path, if the path is an existing folder.
     *
     * @param text The path
     * @return The path with the first entry appended, empty if the path is not an existing folder
     *         or the folder is empty
     */
    private Optional<String> appendFirstEntry (final String text)
    {
        if (text.isEmpty ())
            return Optional.empty ();

        // Note: appending the separator before testing turns a Windows drive like 'C:' into its
        // root folder instead of the current folder of that drive
        final int separatorIndex = getLastSeparatorIndex (text);
        final String folder = separatorIndex == text.length () - 1 ? text : text + getSeparator (text, separatorIndex);
        if (!new File (folder).isDirectory ())
            return Optional.empty ();
        final List<String> entries = this.getEntries (folder);
        return entries.isEmpty () ? Optional.empty () : Optional.of (folder + entries.get (0));
    }


    /**
     * Replace the last part of the path with the next or previous entry of its folder. If the last
     * part is not a complete entry, the first/last entry which starts with it is used, otherwise
     * the first/last entry of the folder. Stops at the first and last entry.
     *
     * @param text The path
     * @param next True to step to the next entry, false to step to the previous one
     * @return The new path, which might be identical to the given one, empty if the folder of the
     *         path does not exist
     */
    private Optional<String> stepEntry (final String text, final boolean next)
    {
        if (text.isEmpty ())
            return Optional.empty ();

        final int separatorIndex = getLastSeparatorIndex (text);
        final String folder = text.substring (0, separatorIndex + 1);
        if (!folder.isEmpty () && !new File (folder).isDirectory ())
            return Optional.empty ();

        final List<String> entries = this.getEntries (folder);
        if (entries.isEmpty ())
            return Optional.of (text);

        final String name = text.substring (separatorIndex + 1);
        int index = indexOfIgnoreCase (entries, name);
        if (index >= 0)
            index = Math.max (0, Math.min (entries.size () - 1, index + (next ? 1 : -1)));
        else
        {
            final List<String> matches = new ArrayList<> ();
            for (final String entry: entries)
                if (entry.regionMatches (true, 0, name, 0, name.length ()))
                    matches.add (entry);
            final List<String> candidates = matches.isEmpty () ? entries : matches;
            index = entries.indexOf (candidates.get (next ? 0 : candidates.size () - 1));
        }
        return Optional.of (folder + entries.get (index));
    }


    /**
     * Get the names of the visible sub-folders (and files, if enabled) of the given folder: the
     * folders first, each group in alphabetical order. Hidden entries and the ones whose names
     * start with a dot are skipped. An empty folder text returns the roots of the file system (e.g.
     * the drives on Windows). The result of the last folder is cached.
     *
     * @param folder The folder, ends with a separator if not empty
     * @return The names of the entries
     */
    private List<String> getEntries (final String folder)
    {
        final boolean withFiles = this.includeFiles.getAsBoolean ();
        if (folder.equals (this.cachedFolder) && withFiles == this.cachedIncludesFiles)
            return this.cachedEntries;

        final List<String> folders = new ArrayList<> ();
        final List<String> files = new ArrayList<> ();
        final File [] children = folder.isEmpty () ? File.listRoots () : new File (folder).listFiles ();
        if (children != null)
            for (final File child: children)
                if (folder.isEmpty ())
                    folders.add (child.getPath ());
                else if (!isHidden (child))
                    if (child.isDirectory ())
                        folders.add (child.getName ());
                    else if (withFiles && child.isFile ())
                        files.add (child.getName ());
        folders.sort (String.CASE_INSENSITIVE_ORDER);
        files.sort (String.CASE_INSENSITIVE_ORDER);
        folders.addAll (files);

        this.cachedFolder = folder;
        this.cachedIncludesFiles = withFiles;
        this.cachedEntries = folders;
        return folders;
    }


    /**
     * Test if a folder or file should not be offered: hidden ones and the ones whose names start
     * with a dot. The latter are only hidden on Unix-like systems but are usually also not of
     * interest on Windows (e.g. '.git').
     *
     * @param file The folder or file to test
     * @return True if it should not be offered
     */
    private static boolean isHidden (final File file)
    {
        return file.getName ().startsWith (".") || file.isHidden ();
    }


    /**
     * Get the index of the entry which is equal to the given name, ignoring the case. An exact
     * match is preferred, since some file systems differentiate the case.
     *
     * @param entries The entries to search
     * @param name The name to find
     * @return The index or -1 if not found
     */
    private static int indexOfIgnoreCase (final List<String> entries, final String name)
    {
        final int index = entries.indexOf (name);
        if (index >= 0)
            return index;
        for (int i = 0; i < entries.size (); i++)
            if (entries.get (i).equalsIgnoreCase (name))
                return i;
        return -1;
    }


    /**
     * Get the index of the last path separator. The slash is accepted on all operating systems.
     *
     * @param text The path
     * @return The index or -1 if the text contains no separator
     */
    private static int getLastSeparatorIndex (final String text)
    {
        final int index = text.lastIndexOf ('/');
        if (File.separatorChar == '/')
            return index;
        return Math.max (index, text.lastIndexOf (File.separatorChar));
    }


    /**
     * Get the separator to append to the path: the one which the path already uses, otherwise the
     * one of the operating system.
     *
     * @param text The path
     * @param separatorIndex The index of the last separator in the path or -1
     * @return The separator
     */
    private static String getSeparator (final String text, final int separatorIndex)
    {
        return separatorIndex >= 0 ? text.substring (separatorIndex, separatorIndex + 1) : File.separator;
    }


    /**
     * A skin for the text field which draws the completion text behind the end of the text.
     */
    private static class CompletionSkin extends TextFieldSkin
    {
        private final Text      completionText;
        private final Pane      completionPane = new Pane ();
        private final Rectangle clip           = new Rectangle ();


        /**
         * Constructor.
         *
         * @param textField The text field
         * @param completionText The text node which displays the completion
         */
        public CompletionSkin (final TextField textField, final Text completionText)
        {
            super (textField);

            this.completionText = completionText;
            this.completionPane.getChildren ().add (completionText);
            // Not managed, otherwise the completion would change the preferred size of the field
            this.completionPane.setManaged (false);
            this.completionPane.setMouseTransparent (true);
            this.completionPane.setClip (this.clip);
            this.getChildren ().add (this.completionPane);
        }


        /** {@inheritDoc} */
        @Override
        protected void layoutChildren (final double x, final double y, final double w, final double h)
        {
            super.layoutChildren (x, y, w, h);

            this.completionPane.resizeRelocate (x, y, w, h);
            this.clip.setWidth (w);
            this.clip.setHeight (h);

            final TextField textField = this.getSkinnable ();
            final Font font = textField.getFont ();
            if (!font.equals (this.completionText.getFont ()))
                this.completionText.setFont (font);

            // Place the baseline exactly like the text field places the one of its text
            final double ascent = this.completionText.getBaselineOffset ();
            final double descent = this.completionText.getLayoutBounds ().getHeight () - ascent;
            final double baseline = switch (textField.getAlignment ().getVpos ())
            {
                case TOP -> ascent;
                case CENTER -> (ascent + h - descent) / 2;
                default -> h - descent;
            };

            final Rectangle2D endBounds = this.getCharacterBounds (textField.getLength ());
            this.completionText.setX (endBounds.getMaxX () - x);
            this.completionText.setY (baseline);
        }
    }
}
