package cn.iocoder.yudao.module.agent.service.runtime;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.agent.controller.admin.vo.AgentToolTraceVO;
import io.agentscope.harness.agent.HarnessAgent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import reactor.core.Disposable;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * ERP Agent 运行态注册表与会话生命周期锁：
 * 统一管理活跃运行（对话/压缩）及并发互斥，避免会话管理、压缩与流式执行之间相互耦合。
 */
@Component
public class AgentRunRegistry {

    private final ConcurrentHashMap<String, ActiveRun> activeRuns = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ReentrantLock> sessionLifecycleLocks = new ConcurrentHashMap<>();

    public String buildRunKey(Long userId, String sessionKey) {
        return userId + ":" + sessionKey;
    }

    public ReentrantLock lifecycleLock(String runKey) {
        return sessionLifecycleLocks.computeIfAbsent(runKey, key -> new ReentrantLock());
    }

    public void unlockAfterTransaction(ReentrantLock lock) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    lock.unlock();
                }
            });
            return;
        }
        lock.unlock();
    }

    public boolean tryRegister(String runKey, ActiveRun run) {
        return activeRuns.putIfAbsent(runKey, run) == null;
    }

    public ActiveRun get(String runKey) {
        return activeRuns.get(runKey);
    }

    public boolean remove(String runKey, ActiveRun run) {
        return activeRuns.remove(runKey, run);
    }

    public boolean isSessionRunning(Long userId, String sessionKey) {
        if (userId == null || StrUtil.isBlank(sessionKey)) {
            return false;
        }
        ActiveRun run = activeRuns.get(buildRunKey(userId, sessionKey));
        return run != null && !run.compacting && !run.finalized.get();
    }

    public void stopChatIfActive(Long userId, String sessionKey) {
        ActiveRun run = activeRuns.get(buildRunKey(userId, sessionKey));
        if (run != null && !run.compacting) {
            requestRunStop(run);
            awaitRunFinished(run);
        }
    }

    public void requestRunStop(ActiveRun run) {
        Runnable abort;
        synchronized (run.startLock) {
            run.interrupted.set(true);
            abort = run.abort;
        }
        if (abort != null) {
            abort.run();
            return;
        }
        interruptActiveRun(run);
    }

    public void interruptActiveRun(ActiveRun run) {
        try {
            if (run.agent != null) {
                run.agent.interrupt(String.valueOf(run.userId), run.sessionKey);
            }
        } catch (Exception ignored) {
        }
        try {
            if (run.subscription != null && !run.subscription.isDisposed()) {
                run.subscription.dispose();
            }
        } catch (Exception ignored) {
        }
    }

    public boolean awaitRunFinished(ActiveRun run) {
        try {
            return run.finished.await(5, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    public void safeCloseAgent(HarnessAgent agent) {
        if (agent == null) {
            return;
        }
        try {
            agent.close();
        } catch (Exception ignored) {
        }
    }

    public static class ActiveRun {
        public final Long userId;
        public final String sessionKey;
        public final boolean compacting;
        public final Object startLock = new Object();
        public final Object stateLock = new Object();
        public final AtomicBoolean interrupted = new AtomicBoolean(false);
        public final AtomicBoolean finalized = new AtomicBoolean(false);
        public final CountDownLatch finished = new CountDownLatch(1);
        public final StringBuilder thinkingBuffer = new StringBuilder();
        public final StringBuilder replyBuffer = new StringBuilder();
        public final List<AgentToolTraceVO> liveTraces = new ArrayList<>();
        public final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();
        public final AtomicInteger lastInputTokens = new AtomicInteger(0);
        public volatile String modelDisplayName;
        public volatile String providerCode;
        public volatile String summaryBeforeRun;
        public volatile HarnessAgent agent;
        public volatile Disposable subscription;
        public volatile Runnable abort;

        public ActiveRun(Long userId, String sessionKey) {
            this(userId, sessionKey, false);
        }

        public ActiveRun(Long userId, String sessionKey, boolean compacting) {
            this.userId = userId;
            this.sessionKey = sessionKey;
            this.compacting = compacting;
        }

        public static ActiveRun forCompaction(Long userId, String sessionKey) {
            return new ActiveRun(userId, sessionKey, true);
        }
    }

}
