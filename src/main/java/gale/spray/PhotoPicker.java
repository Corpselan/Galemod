package gale.spray;

import com.sun.jna.platform.win32.Advapi32Util;
import com.sun.jna.platform.win32.WinReg;

import javax.swing.BorderFactory;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.LookAndFeel;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.filechooser.FileSystemView;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.GridLayout;
import java.awt.HeadlessException;
import java.awt.Image;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The window to pick photos in, with a preview. Not java.awt.FileDialog: Windows' own file window moves the whole
 * process into the folder the player goes to, and everything the game opens by a relative path (its folder is ".\" in
 * some launchers) is then looked for, and written, there.
 */
final class PhotoPicker {
    private static final int PREVIEW = 200;
    /** the folder of the last photo picked */
    private static File last;

    private PhotoPicker() { }

    /** Shows the window and waits for it; nothing picked is an empty array. Not on the game thread. */
    static File[] pick() throws Exception {
        AtomicReference<File[]> picked = new AtomicReference<>(new File[0]);
        EventQueue.invokeAndWait(() -> picked.set(show()));
        return picked.get();
    }

    private static File[] show() {
        LookAndFeel before = UIManager.getLookAndFeel();
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception keepTheOther) {
            // only its looks
        }
        try {
            Map<String, File> places = places();
            if (last == null) last = places.getOrDefault("下载", places.get("图片"));
            JFileChooser c = new JFileChooser(last) {
                @Override
                protected void setup(FileSystemView view) {
                    // Forge has a security manager, and with one Java looks up every shortcut on the desktop and in the
                    // quick access list, at the start and for each folder opened: seconds each time
                    putClientProperty("FileChooser.useShellFolder", Boolean.FALSE);
                    super.setup(view);
                }

                @Override
                protected JDialog createDialog(Component parent) throws HeadlessException {
                    JDialog d = super.createDialog(parent);
                    // in front of the game
                    d.setAlwaysOnTop(true);
                    return d;
                }
            };
            c.setDialogTitle("选择要喷漆的照片（可以多选）");
            c.setMultiSelectionEnabled(true);
            c.setAcceptAllFileFilterUsed(false);
            c.setFileFilter(new FileNameExtensionFilter("照片（PNG、JPG、GIF、BMP）", "png", "jpg", "jpeg", "gif", "bmp"));
            c.setPreferredSize(new Dimension(820, 520));
            JPanel side = new JPanel(new BorderLayout(0, 10));
            side.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 0));
            side.add(buttons(c, places), BorderLayout.NORTH);
            side.add(preview(c), BorderLayout.CENTER);
            c.setAccessory(side);
            if (c.showDialog(null, "上传") != JFileChooser.APPROVE_OPTION) return new File[0];
            last = c.getCurrentDirectory();
            return c.getSelectedFiles();
        } finally {
            try {
                UIManager.setLookAndFeel(before);
            } catch (Exception keepTheNew) {
                // only its looks
            }
        }
    }

    /** Where photos usually are, and the drives. The folders come from Windows: they may be moved (OneDrive, another drive). */
    private static Map<String, File> places() {
        Map<String, File> out = new LinkedHashMap<>();
        String[][] folders = { { "桌面", "Desktop", "Desktop" }, { "下载", "{374DE290-123F-4565-9164-39C4925E467B}", "Downloads" }, { "图片", "My Pictures", "Pictures" } };
        for (String[] f : folders) {
            File dir = null;
            try {
                dir = new File(Advapi32Util.registryGetStringValue(WinReg.HKEY_CURRENT_USER, "Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\Shell Folders", f[1]));
            } catch (Throwable notWindows) {
                // the usual place then
            }
            if (dir == null || !dir.isDirectory()) dir = new File(System.getProperty("user.home"), f[2]);
            if (dir.isDirectory()) out.put(f[0], dir);
        }
        File[] drives = File.listRoots();
        if (drives != null) for (File d : drives) out.put(d.getPath(), d);
        return out;
    }

    private static JPanel buttons(JFileChooser c, Map<String, File> places) {
        JPanel p = new JPanel(new GridLayout(0, 3, 4, 4));
        places.forEach((name, dir) -> {
            JButton b = new JButton(name);
            b.setToolTipText(dir.getPath());
            b.addActionListener(e -> c.setCurrentDirectory(dir));
            p.add(b);
        });
        return p;
    }

    /** Shows the selected photo. */
    private static JLabel preview(JFileChooser c) {
        JLabel label = new JLabel("", JLabel.CENTER);
        label.setPreferredSize(new Dimension(PREVIEW + 20, PREVIEW));
        c.addPropertyChangeListener(JFileChooser.SELECTED_FILE_CHANGED_PROPERTY, e -> {
            File f = c.getSelectedFile();
            label.setIcon(null);
            label.setText("");
            if (f == null || !f.isFile()) return;
            Thread t = new Thread(() -> {
                ImageIcon icon = null;
                String why = null;
                try {
                    BufferedImage img = PhotoReader.read(f);
                    double k = Math.min(1, PREVIEW / (double) Math.max(img.getWidth(), img.getHeight()));
                    icon = new ImageIcon(img.getScaledInstance(Math.max(1, (int) (img.getWidth() * k)), Math.max(1, (int) (img.getHeight() * k)), Image.SCALE_SMOOTH));
                } catch (IOException bad) {
                    why = "<html>" + bad.getMessage() + "</html>";
                }
                ImageIcon shown = icon;
                String text = why;
                SwingUtilities.invokeLater(() -> {
                    // another one may be selected by now
                    if (!f.equals(c.getSelectedFile())) return;
                    label.setIcon(shown);
                    label.setText(text);
                });
            }, "Gale spray preview");
            t.setDaemon(true);
            t.start();
        });
        return label;
    }
}
