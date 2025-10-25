package com.example.mdp;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;

public class ManualAddDialog extends DialogFragment {

    public interface OnConfirmListener {
        void onConfirm(int x, int y, SquareCell.Face face);
    }

    private OnConfirmListener listener;
    public void setOnConfirmListener(OnConfirmListener l) { this.listener = l; }

    @NonNull @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        View v = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_manual_add, null);
        EditText inputX = v.findViewById(R.id.inputX);
        EditText inputY = v.findViewById(R.id.inputY);
        Spinner spinner  = v.findViewById(R.id.spinnerSide);

        spinner.setAdapter(new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{"TOP","BOTTOM","LEFT","RIGHT"}
        ));

        return new AlertDialog.Builder(requireContext())
                .setTitle("Add Obstacle")
                .setView(v)
                .setPositiveButton("Add", (d,w) -> {
                    int x = -1, y = -1;
                    try { x = Integer.parseInt(inputX.getText().toString().trim()); } catch (Exception ignored) {}
                    try { y = Integer.parseInt(inputY.getText().toString().trim()); } catch (Exception ignored) {}
                    String side = (String) spinner.getSelectedItem();
                    SquareCell.Face face = SquareCell.Face.TOP;
                    if ("BOTTOM".equals(side)) face = SquareCell.Face.BOTTOM;
                    else if ("LEFT".equals(side)) face = SquareCell.Face.LEFT;
                    else if ("RIGHT".equals(side)) face = SquareCell.Face.RIGHT;

                    if (listener != null) listener.onConfirm(x, y, face);
                })
                .setNegativeButton("Cancel", null)
                .create();
    }
}
