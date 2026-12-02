package com.hsinogyu;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.regex.Pattern;

public class Main {

    // 윈도우 파일명 금지 문자 + 탭 같은 제어 문자
    private static final Pattern FORBIDDEN = Pattern.compile("[\\\\/:*?\"<>|\\p{Cntrl}]");
    private static final int MAX_FAILURES_SHOWN = 10;

    public static void main(String[] args) {
        // Swing은 이벤트 디스패치 스레드(EDT)에서 다룸
        SwingUtilities.invokeLater(Main::run);
    }

    private static void run() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception e) {
            e.printStackTrace();
        }

        // 이름 입력
        String baseName = askBaseName();
        if (baseName == null) {
            showCanceled();
            return;
        }

        // 폴더 선택
        File folder = askFolder();
        if (folder == null) {
            showCanceled();
            return;
        }

        // 실행 전 확인
        if (!confirm(folder, baseName)) {
            showCanceled();
            return;
        }

        // 이름 변경 실행
        ImageRenamer.Result result;
        try {
            result = renameWithProgress(folder, baseName);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            String detail = cause.getMessage() != null ? cause.getMessage() : cause.toString();
            showMessage("작업 중 오류가 발생했습니다.\n" + detail, "오류", JOptionPane.ERROR_MESSAGE);
            return;
        }

        // 결과 안내
        showResult(result);
    }

    /* 올바른 이름을 입력받아 반환, 취소 시 null 반환 */
    private static String askBaseName() {
        while (true) {
            String input = JOptionPane.showInputDialog(null,
                    "파일 이름을 입력하세요 (예: 여행 → 여행001.jpg)",
                    "이름 입력", JOptionPane.QUESTION_MESSAGE);

            if (input == null) {
                return null;
            }

            input = input.trim();
            if (input.isEmpty()) {
                showMessage("이름을 입력해 주세요.", "오류", JOptionPane.ERROR_MESSAGE);
            } else if (FORBIDDEN.matcher(input).find()) {
                showMessage("다음 문자는 사용할 수 없습니다:  \\ / : * ? \" < > |\n(탭 같은 제어 문자 포함)",
                        "오류", JOptionPane.ERROR_MESSAGE);
            } else {
                return input;
            }
        }
    }

    /* 폴더 선택 창 표시, 취소 시 null 반환 */
    private static File askFolder() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("이미지가 들어 있는 폴더를 선택하세요");
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);

        if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
            return chooser.getSelectedFile();
        }
        return null;
    }

    /* 실행 전 확인, 계속하면 true 반환 */
    private static boolean confirm(File folder, String baseName) {
        String message = String.format("%s\n\n이 폴더의 이미지 파일 이름을 %s001, %s002 ... 형식으로 바꿉니다.\n계속할까요?",
                folder.getAbsolutePath(), baseName, baseName);
        int answer = JOptionPane.showConfirmDialog(null, message, "확인",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        return answer == JOptionPane.OK_OPTION;
    }

    /*
     * 이름 변경은 백그라운드 스레드(SwingWorker)에서 실행하고, 끝날 때까지 진행 창을 띄워 둠
     * SwingWorker 스레드는 데몬 스레드라서, 작업 중에 창이 하나도 없으면 프로그램이 먼저 종료될 수 있음
     */
    private static ImageRenamer.Result renameWithProgress(File folder, String baseName) throws ExecutionException {
        JDialog dialog = createProgressDialog();

        SwingWorker<ImageRenamer.Result, Void> worker = new SwingWorker<>() {
            @Override
            protected ImageRenamer.Result doInBackground() {
                return new ImageRenamer().rename(folder, baseName);
            }

            @Override
            protected void done() {
                dialog.dispose();
            }
        };

        worker.execute();
        dialog.setVisible(true); // 모달 창이라 done()에서 dispose()할 때까지 여기서 대기

        try {
            return worker.get(); // 이미 끝난 상태라 바로 반환
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private static JDialog createProgressDialog() {
        JProgressBar bar = new JProgressBar();
        bar.setIndeterminate(true);

        JPanel panel = new JPanel(new BorderLayout(0, 8));
        panel.setBorder(BorderFactory.createEmptyBorder(16, 20, 16, 20));
        panel.add(new JLabel("파일 이름을 바꾸는 중입니다..."), BorderLayout.NORTH);
        panel.add(bar, BorderLayout.CENTER);

        JDialog dialog = new JDialog((Frame) null, "진행 중", true);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE); // 작업 중에는 닫히지 않게
        dialog.setContentPane(panel);
        dialog.pack();
        dialog.setLocationRelativeTo(null);
        return dialog;
    }

    private static void showResult(ImageRenamer.Result result) {
        if (result.aborted()) {
            showMessage("파일을 옮기지 못해 작업을 취소했습니다. 이미 옮긴 파일은 원래 이름으로 되돌렸습니다.\n"
                            + "다른 프로그램에서 열려 있다면 닫고 다시 실행해 주세요."
                            + toLines(result.failures()),
                    "취소됨", JOptionPane.ERROR_MESSAGE);
            return;
        }

        if (result.totalCount() == 0) {
            showMessage("이름을 바꿀 이미지가 없습니다.\n(이미지가 아니라 건너뛴 파일 " + result.skippedCount() + "개)",
                    "완료", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        String message = String.format("작업이 완료되었습니다!\n전체 %d개 / 성공 %d개 / 실패 %d개",
                result.totalCount(), result.successCount(), result.failCount());
        if (result.skippedCount() > 0) {
            message += "\n이미지가 아니라 건너뛴 파일 " + result.skippedCount() + "개";
        }
        message += toLines(result.failures());

        int type = result.failCount() == 0 ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.WARNING_MESSAGE;
        showMessage(message, "완료", type);
    }

    /* 실패 목록을 최대 MAX_FAILURES_SHOWN줄까지 문자열로 */
    private static String toLines(List<String> failures) {
        StringBuilder sb = new StringBuilder();
        failures.stream()
                .limit(MAX_FAILURES_SHOWN)
                .forEach(f -> sb.append("\n· ").append(f));
        if (failures.size() > MAX_FAILURES_SHOWN) {
            sb.append("\n… 외 ").append(failures.size() - MAX_FAILURES_SHOWN).append("개");
        }
        return sb.toString();
    }

    private static void showCanceled() {
        showMessage("작업이 취소되었습니다.", "취소", JOptionPane.INFORMATION_MESSAGE);
    }

    private static void showMessage(String message, String title, int messageType) {
        JOptionPane.showMessageDialog(null, message, title, messageType);
    }
}
