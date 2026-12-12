package net.movingbits.grid;

import androidx.annotation.StringRes;

/**
 * What is missing from a single block of a statement. Unlike a {@link SqlFinding}, which
 * judges the statement as a whole, a gap belongs to one chip: the editor marks that chip and
 * names the gap under the clause it stands in, so the user sees where to go on.
 */
public enum SqlGap {

    /** A comparison with nothing on its left. */
    LEFT_MISSING(R.string.grid_sql_gap_left_missing),
    /** A comparison without an operator. */
    OPERATOR_MISSING(R.string.grid_sql_gap_operator_missing),
    /** Fewer values on the right than the operator takes. */
    OPERAND_MISSING(R.string.grid_sql_gap_operand_missing),
    /** More values on the right than the operator takes; only a stored statement gets there. */
    OPERAND_EXCESS(R.string.grid_sql_gap_operand_excess),
    /** A function call without a single parameter. */
    ARGUMENT_MISSING(R.string.grid_sql_gap_argument_missing),
    /** A join without a table. */
    JOIN_TABLE_MISSING(R.string.grid_sql_gap_join_table_missing),
    /** A join without a condition to tie it to the rest. */
    JOIN_CONDITION_MISSING(R.string.grid_sql_gap_join_condition_missing);

    private final int labelRes;

    SqlGap(final @StringRes int labelRes) {
        this.labelRes = labelRes;
    }

    /** The hint shown under the clause. */
    @StringRes
    public int getLabelRes() {
        return labelRes;
    }
}
