package com.miaxis.fpr220.fragment;

import android.os.Bundle;
import android.view.View;

import com.miaxis.fpr220.MainViewModel;
import com.miaxis.fpr220.R;
import com.miaxis.fpr220.databinding.FragmentSettingBinding;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

public class FragmentSetting extends BaseBindingFragment<FragmentSettingBinding> implements View.OnClickListener {
    private static final String TAG = FragmentSetting.class.getName();
    private MainViewModel mMainViewModel;

    public FragmentSetting(String title) {super(title);}

    public FragmentSetting() {super("Setting");}

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        mMainViewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        binding.setViewModel(mMainViewModel);
        binding.setOnClickListener(this);
    }

    @Override
    protected int initLayout() {
        return R.layout.fragment_setting;
    }

    @Override
    protected void initView(@NonNull FragmentSettingBinding binding, @Nullable Bundle savedInstanceState) {
    }

    @Override
    public void onClick(View v) {}
}
