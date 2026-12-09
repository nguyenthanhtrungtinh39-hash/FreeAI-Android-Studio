package com.example.freeai;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

/** Regression tests for the model-independent orchestration contract. */
public class AgentOrchestratorTest {
    private static class FakeProvider implements ModelProvider {
        final List<String> prompts = new ArrayList<>();
        boolean failOnSecond;
        @Override public String getId() { return "fake-test"; }
        @Override public String getDisplayName() { return "Fake test provider"; }
        @Override public boolean isReady() { return true; }
        @Override public String generate(String systemPrompt, List<ChatTurn> turns,
                                         CancellationToken cancellation) throws Exception {
            prompts.add(systemPrompt);
            if (failOnSecond && prompts.size() == 2) throw new IllegalStateException("simulated failure");
            assertEquals(1, turns.size());
            assertEquals(ChatTurn.Role.USER, turns.get(0).getRole());
            assertTrue(turns.get(0).getContent().contains("YÊU CẦU GỐC"));
            return "result-" + prompts.size();
        }
    }

    @Test public void runsRolesSequentiallyAndPreservesOutputs() throws Exception {
        FakeProvider provider = new FakeProvider();
        AgentOrchestrator orchestrator = new AgentOrchestrator(provider);
        AgentOrchestrator.RunResult result = orchestrator.run(
            "Build a sample Android screen",
            Arrays.asList(AgentRole.PLANNER, AgentRole.REVIEWER),
            null, null
        );
        assertEquals(2, result.getOutputs().size());
        assertEquals("result-1", result.getOutputs().get(0).getContent());
        assertEquals("result-2", result.getOutputs().get(1).getContent());
        assertTrue(provider.prompts.get(0).contains("PROJECT MANAGER"));
        assertTrue(provider.prompts.get(1).contains("INDEPENDENT CODE REVIEWER"));
        assertNotNull(result.getRunId());
    }

    @Test public void stopsPipelineWhenProviderFails() throws Exception {
        FakeProvider provider = new FakeProvider();
        provider.failOnSecond = true;
        try {
            new AgentOrchestrator(provider).run(
                "Test failure handling",
                Arrays.asList(AgentRole.PLANNER, AgentRole.REVIEWER, AgentRole.BUILD_AGENT),
                null, null
            );
            fail("Expected provider failure");
        } catch (IllegalStateException expected) {
            assertEquals("simulated failure", expected.getMessage());
            assertEquals("Pipeline must stop after the failed role", 2, provider.prompts.size());
        }
    }

    @Test public void rejectsEmptyBriefAndUnavailableProvider() throws Exception {
        FakeProvider provider = new FakeProvider();
        AgentOrchestrator orchestrator = new AgentOrchestrator(provider);
        try {
            orchestrator.run("  ", Arrays.asList(AgentRole.PLANNER), null, null);
            fail("Expected empty brief rejection");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("empty"));
        }

        ModelProvider unavailable = new FakeProvider() {
            @Override public boolean isReady() { return false; }
        };
        try {
            new AgentOrchestrator(unavailable).run(
                "Valid brief", Arrays.asList(AgentRole.PLANNER), null, null);
            fail("Expected unavailable provider rejection");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("not ready"));
        }
    }

    @Test public void rejectsNullRolesBeforeCallingProvider() throws Exception {
        FakeProvider provider = new FakeProvider();
        try {
            new AgentOrchestrator(provider).run(
                "Null role test", Arrays.asList(AgentRole.PLANNER, null), null, null);
            fail("Expected null role rejection");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("null role"));
            assertTrue(provider.prompts.isEmpty());
        }
    }

    @Test public void honorsCancellationBeforeFirstRole() throws Exception {
        FakeProvider provider = new FakeProvider();
        AgentOrchestrator.Cancellation cancelled = new AgentOrchestrator.Cancellation() {
            @Override public boolean isCancellationRequested() { return true; }
        };
        try {
            new AgentOrchestrator(provider).run(
                "Cancellation test",
                Arrays.asList(AgentRole.PLANNER, AgentRole.REVIEWER),
                cancelled, null
            );
            fail("Expected cancellation");
        } catch (InterruptedException expected) {
            assertTrue(provider.prompts.isEmpty());
        }
    }

    @Test public void discardsResponseWhenCancelledDuringInference() throws Exception {
        final boolean[] cancelled = {false};
        FakeProvider provider = new FakeProvider() {
            @Override public String generate(String systemPrompt, List<ChatTurn> turns,
                                             CancellationToken token) {
                prompts.add(systemPrompt);
                cancelled[0] = true;
                return "late response";
            }
        };
        AgentOrchestrator.Cancellation token = new AgentOrchestrator.Cancellation() {
            @Override public boolean isCancellationRequested() { return cancelled[0]; }
        };
        final boolean[] completed = {false};
        AgentOrchestrator.Listener listener = new AgentOrchestrator.Listener() {
            @Override public void onAgentStarted(AgentRole role, int index, int total) { }
            @Override public void onAgentCompleted(AgentRole role, String output) {
                fail("Cancelled response must not be published");
            }
            @Override public void onPipelineCompleted(AgentOrchestrator.RunResult result) {
                completed[0] = true;
            }
            @Override public void onError(AgentRole role, Exception error) {
                fail("Cancellation is not a provider error");
            }
        };
        try {
            new AgentOrchestrator(provider).run(
                "Cancel during inference", Arrays.asList(AgentRole.PLANNER), token, listener);
            fail("Expected cancellation");
        } catch (InterruptedException expected) {
            assertFalse(completed[0]);
            assertEquals(1, provider.prompts.size());
        }
    }
}
