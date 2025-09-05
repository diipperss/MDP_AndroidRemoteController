package com.example.mdp;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;

public class ObstacleModal extends DialogFragment {

    private static final String ARG_OBSTACLE_NUMBER = "obstacle_number";

    public interface OnSideSelectedListener {
        void onSideSelected(int obstacleNumber, String side);
    }
    private OnSideSelectedListener listener;

    private int obstacleNumber;

    public static ObstacleModal newInstance(int obstacleNumber) {
        ObstacleModal modal = new ObstacleModal();
        Bundle args = new Bundle();
        args.putInt(ARG_OBSTACLE_NUMBER, obstacleNumber);
        modal.setArguments(args);
        return modal;
    }

    public void setOnSideSelectedListener(OnSideSelectedListener listener) {
        this.listener = listener;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.modal_obstacle, container, false);

        if (getArguments() != null) {
            obstacleNumber = getArguments().getInt(ARG_OBSTACLE_NUMBER);
        }

        TextView obstacleText = view.findViewById(R.id.obstacleNumberText);
        obstacleText.setText("Obstacle " + obstacleNumber);

        // Buttons for selecting side
        Button topBtn = view.findViewById(R.id.topBtn);
        Button bottomBtn = view.findViewById(R.id.bottomBtn);
        Button leftBtn = view.findViewById(R.id.leftBtn);
        Button rightBtn = view.findViewById(R.id.rightBtn);

        View.OnClickListener sideClick = v -> {
            String side = "";
            if (v == topBtn) side = "TOP";
            else if (v == bottomBtn) side = "BOTTOM";
            else if (v == leftBtn) side = "LEFT";
            else if (v == rightBtn) side = "RIGHT";

            if (listener != null) {
                listener.onSideSelected(obstacleNumber, side);
            }
            dismiss();
        };

        topBtn.setOnClickListener(sideClick);
        bottomBtn.setOnClickListener(sideClick);
        leftBtn.setOnClickListener(sideClick);
        rightBtn.setOnClickListener(sideClick);

        return view;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog dialog = super.onCreateDialog(savedInstanceState);
        dialog.setCanceledOnTouchOutside(true);
        return dialog;
    }
}

