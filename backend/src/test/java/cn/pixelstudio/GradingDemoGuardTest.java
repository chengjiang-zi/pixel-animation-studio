package cn.pixelstudio;

import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GradingDemoGuardTest {
    private static final String MARKER = GradingDemoAccounts.MARKER;
    private static final String DISPOSABLE = "PIXEL_GRADING_DISPOSABLE";
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final Environment env = mock(Environment.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final GradingDemoAccounts demo = new GradingDemoAccounts(accounts, encoder, env);

    private void disposableH2() {
        when(accounts.engine()).thenReturn("H2");
        when(env.getProperty(DISPOSABLE, Boolean.class, false)).thenReturn(true);
    }

    private void mockInputs() {
        for (String role : new String[]{"CREATOR", "REVIEWER", "ADMIN"}) {
            String input = role.substring(0, 1) + "0".repeat(role.equals("ADMIN") ? 59 : 11);
            when(env.getProperty("PIXEL_GRADING_" + role + "_PASSWORD", "")).thenReturn(input);
            when(encoder.encode(input)).thenReturn("mock:" + role);
        }
    }

    private void assertRejectedWithoutWrites() {
        assertThrows(IllegalStateException.class, () -> demo.run(null));
        verifyNoInteractions(encoder);
        verify(accounts, never()).insert(any(), any(), any());
        verify(accounts, never()).markSeeded(any());
    }

    @Test void rejectsOtherEnginesEvenWithOptIn() {
        when(accounts.engine()).thenReturn("PostgreSQL");
        when(env.getProperty(DISPOSABLE, Boolean.class, false)).thenReturn(true);
        assertRejectedWithoutWrites();
        verify(accounts, never()).seeded(any());
    }

    @Test void h2RequiresExplicitOptIn() {
        when(env.getProperty(DISPOSABLE, Boolean.class, false)).thenReturn(false);
        when(accounts.engine()).thenReturn("H2");
        assertRejectedWithoutWrites();
        verify(env).getProperty(DISPOSABLE, Boolean.class, false);
        verify(accounts, never()).seeded(any());
    }

    @Test void rejectsUnmarkedDatabaseWithExistingData() {
        disposableH2();
        when(accounts.hasData()).thenReturn(true);
        assertRejectedWithoutWrites();
        verify(env, never()).getProperty(anyString(), eq(""));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CREATOR", "REVIEWER", "ADMIN"})
    void missingInputForAnyRolePreventsAllWrites(String role) {
        disposableH2();
        mockInputs();
        when(env.getProperty("PIXEL_GRADING_" + role + "_PASSWORD", "")).thenReturn("");
        assertRejectedWithoutWrites();
    }

    @ParameterizedTest
    @ValueSource(strings = {"D1234567890", "123456789012", "abcdefghijkl", "D 1234567890", "D中1234567890"})
    void rejectsShortOrMalformedInput(String input) {
        disposableH2();
        mockInputs();
        when(env.getProperty("PIXEL_GRADING_ADMIN_PASSWORD", "")).thenReturn(input);
        assertRejectedWithoutWrites();
    }

    @Test void rejectsMoreThanSixtyCharacters() {
        disposableH2();
        mockInputs();
        when(env.getProperty("PIXEL_GRADING_ADMIN_PASSWORD", "")).thenReturn("D" + "0".repeat(60));
        assertRejectedWithoutWrites();
    }

    @Test void rejectsDuplicateInputsAcrossRoles() {
        disposableH2();
        mockInputs();
        String creator = env.getProperty("PIXEL_GRADING_CREATOR_PASSWORD", "");
        when(env.getProperty("PIXEL_GRADING_REVIEWER_PASSWORD", "")).thenReturn(creator);
        assertRejectedWithoutWrites();
    }

    @Test void mapsEachRoleAndMarksOnlyAfterAllThreeInserts() {
        disposableH2();
        mockInputs();
        var seeded = new AtomicBoolean();
        when(accounts.seeded(MARKER)).thenAnswer(call -> seeded.get());
        doAnswer(call -> {
            seeded.set(true);
            return null;
        }).when(accounts).markSeeded(MARKER);

        demo.run(null);
        var order = inOrder(accounts);
        order.verify(accounts, times(3)).insert(any(), any(), any());
        order.verify(accounts).markSeeded(MARKER);
        verify(accounts).insert("demo_creator", "mock:CREATOR", "CREATOR");
        verify(accounts).insert("demo_reviewer", "mock:REVIEWER", "REVIEWER");
        verify(accounts).insert("demo_admin", "mock:ADMIN", "ADMIN");

        clearInvocations(accounts, env, encoder);
        demo.run(null);
        verify(accounts).engine();
        verify(env).getProperty(DISPOSABLE, Boolean.class, false);
        verify(accounts).seeded(MARKER);
        verifyNoMoreInteractions(accounts, env, encoder);
    }
}
