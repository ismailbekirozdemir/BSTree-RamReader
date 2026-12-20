package com.ramreader;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

public class TreeEngine implements AutoCloseable{
    private final ObjectMapper mapper = new ObjectMapper();

    private Process writerProcess;
    private BufferedWriter writerIn;
    private BufferedReader writerOut;

    private Process readerProcess;
    private BufferedWriter readerIn;
    private BufferedReader readerOut;

    private long writerPid;
    private String rootPtrHex;

    public synchronized void start(String writerExePath, String readerExePath) throws IOException {
        try {
            ProcessBuilder writerPb = new ProcessBuilder(writerExePath)
                    .redirectError(ProcessBuilder.Redirect.INHERIT);
            writerProcess = writerPb.start();

            writerIn = new BufferedWriter(new OutputStreamWriter(writerProcess.getOutputStream(), StandardCharsets.UTF_8));
            writerOut = new BufferedReader(new InputStreamReader(writerProcess.getInputStream(), StandardCharsets.UTF_8));

            String readyLine = writerOut.readLine();
            if (readyLine == null || !readyLine.startsWith("READY ")) {
                throw new IOException("writer.exe beklenmeyen baslangic ciktisi verdi: " + readyLine);
            }

            String[] parts = readyLine.trim().split("\\s+");
            if (parts.length < 3) {
                throw new IOException("READY satiri eksik parametre iceriyor: " + readyLine);
            }

            this.writerPid = Long.parseLong(parts[1]);
            this.rootPtrHex = parts[2];

            ProcessBuilder readerPb = new ProcessBuilder(readerExePath, String.valueOf(writerPid), rootPtrHex)
                    .redirectError(ProcessBuilder.Redirect.INHERIT);
            readerProcess = readerPb.start();

            readerIn = new BufferedWriter(new OutputStreamWriter(readerProcess.getOutputStream(), StandardCharsets.UTF_8));
            readerOut = new BufferedReader(new InputStreamReader(readerProcess.getInputStream(), StandardCharsets.UTF_8));

            String readerReady = readerOut.readLine();
            if (!"READY".equals(readerReady)) {
                throw new IOException("reader.exe baglanamadi: " + readerReady);
            }
        } catch (IOException | RuntimeException e) {
            close();
            throw e;
        }
    }

    // 4. Sıra tabanlı senkronizasyon: ADD -> OK -> READ -> JSON
    public synchronized TreeNode add(long val) throws IOException {
        sendToWriter("ADD " + val);
        return readTree();
    }

    // 4. Sıra tabanlı senkronizasyon: DEL -> OK -> READ -> JSON
    public synchronized TreeNode delete(long val) throws IOException {
        sendToWriter("DEL " + val);
        return readTree();
    }

    public synchronized TreeNode readTree() throws IOException {
        ensureAlive();
        readerIn.write("READ\n");
        readerIn.flush();

        String jsonLine = readerOut.readLine();
        if (jsonLine == null || "ERR".equals(jsonLine)) {
            throw new IOException("reader.exe bellek okumada hata dondu: " + jsonLine);
        }

        // JSON "null" ise Jackson doğrudan Java null döndürür
        return mapper.readValue(jsonLine, TreeNode.class);
    }

    private void sendToWriter(String command) throws IOException {
        ensureAlive();
        writerIn.write(command + "\n");
        writerIn.flush();

        String response = writerOut.readLine();
        if (!"OK".equals(response)) {
            throw new IOException("writer.exe komut hatasi (" + command + "): " + response);
        }
    }

    private void ensureAlive() throws IOException {
        if (writerProcess == null || !writerProcess.isAlive()) {
            throw new IOException("writer.exe sureci aktif degil.");
        }
        if (readerProcess == null || !readerProcess.isAlive()) {
            throw new IOException("reader.exe sureci aktif degil.");
        }
    }

    public long getWriterPid() {
        return writerPid;
    }

    public String getRootPtrHex() {
        return rootPtrHex;
    }

    // 5. Temiz kapanış sırası: Önce reader, sonra writer + zorunlu sonlandırma garantisi
    @Override
    public synchronized void close() {
        shutdownProcess(readerProcess, readerIn, readerOut);
        readerProcess = null;
        readerIn = null;
        readerOut = null;

        shutdownProcess(writerProcess, writerIn, writerOut);
        writerProcess = null;
        writerIn = null;
        writerOut = null;
    }

    private void shutdownProcess(Process process, BufferedWriter in, BufferedReader out) {
        if (process == null) {
            return;
        }
        try {
            if (process.isAlive() && in != null) {
                in.write("QUIT\n");
                in.flush();
            }
        } catch (IOException ignored) {
        }

        try {
            // 500 ms içinde temiz kapanmasını bekle; kapanmazsa zombi kalmaması için zorla öldür
            if (!process.waitFor(500, TimeUnit.MILLISECONDS)) {
                process.destroyForcibly();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
        } finally {
            try { if (in != null) in.close(); } catch (IOException ignored) {}
            try { if (out != null) out.close(); } catch (IOException ignored) {}
        }
    }
}
