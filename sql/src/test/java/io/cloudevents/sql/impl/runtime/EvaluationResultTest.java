package io.cloudevents.sql.impl.runtime;

import io.cloudevents.sql.EvaluationException;
import io.cloudevents.sql.impl.ExceptionFactoryImpl;
import org.antlr.v4.runtime.misc.Interval;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class EvaluationResultTest {
    private final ExceptionFactoryImpl factory = new ExceptionFactoryImpl(false);
    private final EvaluationException missing = factory.missingAttribute(Interval.of(0, 0), "x", "x");
    private final EvaluationException math = factory.divisionByZero(Interval.of(4, 8), "1 / 0", 1);

    @Test
    void combinesCausesInOperandOrderThenAppendsTheCurrentException() {
        EvaluationResult left = new EvaluationResult(false, Arrays.asList(math, null, missing));
        EvaluationResult right = new EvaluationResult(false, math);

        EvaluationResult result = new EvaluationResult(false, missing, left, right);

        assertThat(result.causes()).containsExactly(math, missing, math, missing);
        assertThat(result.isMissingAttributeException()).isTrue();
    }

    @Test
    void inheritedCausesAreIndependentOfTheCurrentException() {
        EvaluationResult operand = new EvaluationResult(false, missing);
        EvaluationResult result = new EvaluationResult(false, null, null, operand);

        assertThat(result.isFailed()).isTrue();
        assertThat(result.isMissingAttributeException()).isFalse();
        result.wrapExceptions(List.of(math));
        assertThat(result.causes()).containsExactly(missing, math);
        assertThat(operand.causes()).containsExactly(missing);
    }

    @Test
    void successfulComparisonCanStillAccumulateCauses() {
        EvaluationResult result = new EvaluationResult(true, null, new EvaluationResult(1), new EvaluationResult(1));

        assertThat(result.isFailed()).isFalse();
        assertThat(result.causes()).isEmpty();
        result.wrapExceptions(List.of(math));
        assertThat(result.causes()).containsExactly(math);
    }
}
