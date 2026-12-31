package rqsleditor;

import javax.swing.event.DocumentEvent;
import javax.swing.event.UndoableEditEvent;
import javax.swing.event.UndoableEditListener;
import javax.swing.text.AbstractDocument;
import javax.swing.undo.CompoundEdit;
import javax.swing.undo.UndoManager;
import javax.swing.undo.UndoableEdit;

final class History implements UndoableEditListener {
  private final UndoManager manager = new UndoManager();
  private CompoundEdit typing;
  private int typingEnd = -1;
  private long typingAt;
  private CompoundEdit group;
  private int groupDepth;

  History(int limit) {
    manager.setLimit(Math.max(10, limit));
  }

  void setLimit(int limit) {
    manager.setLimit(Math.max(10, limit));
  }

  @Override
  public void undoableEditHappened(UndoableEditEvent e) {
    UndoableEdit edit = e.getEdit();
    if (group != null) {
      group.addEdit(edit);
      return;
    }
    long now = System.currentTimeMillis();
    if (edit instanceof AbstractDocument.DefaultDocumentEvent) {
      AbstractDocument.DefaultDocumentEvent de = (AbstractDocument.DefaultDocumentEvent) edit;
      if (de.getType() == DocumentEvent.EventType.INSERT && de.getLength() == 1) {
        boolean continues = typing != null && de.getOffset() == typingEnd && now - typingAt < 1000;
        if (!continues) {
          closeTyping();
          typing = new CompoundEdit();
          manager.addEdit(typing);
        }
        typing.addEdit(edit);
        typingEnd = de.getOffset() + 1;
        typingAt = now;
        return;
      }
    }
    closeTyping();
    manager.addEdit(edit);
  }

  private void closeTyping() {
    if (typing != null) {
      typing.end();
      typing = null;
      typingEnd = -1;
    }
  }

  void begin() {
    if (groupDepth++ == 0) {
      closeTyping();
      group = new CompoundEdit();
    }
  }

  void end() {
    if (groupDepth == 0) return;
    if (--groupDepth == 0) {
      CompoundEdit g = group;
      group = null;
      g.end();
      if (g.isSignificant()) manager.addEdit(g);
    }
  }

  boolean canUndo() {
    return manager.canUndo() || typing != null;
  }

  boolean canRedo() {
    return manager.canRedo();
  }

  void undo() {
    closeTyping();
    if (manager.canUndo()) manager.undo();
  }

  void redo() {
    closeTyping();
    if (manager.canRedo()) manager.redo();
  }

  void clear() {
    closeTyping();
    group = null;
    groupDepth = 0;
    manager.discardAllEdits();
  }
}
