package com.example.falldetector;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;

public class HistoryActivity extends AppCompatActivity {

    private ArrayAdapter<String> adapter;
    private TextView emptyText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        emptyText = findViewById(R.id.emptyText);
        ListView list = findViewById(R.id.historyList);

        adapter = new ArrayAdapter<String>(this, R.layout.item_history,
                R.id.historyItemText, new ArrayList<String>());
        list.setAdapter(adapter);

        findViewById(R.id.clearButton).setOnClickListener(v -> {
            FallLog.clear(this);
            refresh();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        adapter.clear();
        adapter.addAll(FallLog.readAll(this));
        adapter.notifyDataSetChanged();
        emptyText.setVisibility(adapter.isEmpty() ? View.VISIBLE : View.GONE);
    }
}