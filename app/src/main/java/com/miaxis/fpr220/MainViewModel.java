package com.miaxis.fpr220;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.TextUtils;
import android.util.Log;

import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;

import com.miaxis.common.MxErrorCode;
import com.miaxis.common.MxImage;
import com.miaxis.common.MxResult;
import com.miaxis.finger.driver.usb.vc.api.CaptureConfig;
import com.miaxis.finger.driver.usb.vc.api.FingerApi;
import com.miaxis.finger.driver.usb.vc.api.FpPreviewCallBack;
import com.miaxis.fingerprint.ISOANSI;
import com.miaxis.justouch.JustouchFingerAPI;

import org.zz.jni.FingerLiveApi;

import java.io.File;
import java.util.Arrays;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainViewModel extends AndroidViewModel {
    private static final String TAG = "MainViewModel";

    public MainViewModel(Application application) {
        super(application);
        Log.d(TAG, "MainViewModel init");
    }

    private FingerApi mFingerDriverApi;
    private JustouchFingerAPI mJustouchApi;
    private final DiskTemplates mDiskTemplates = new DiskTemplates();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public MutableLiveData<Boolean> opened = new MutableLiveData<>(false);
    public MutableLiveData<Boolean> busy = new MutableLiveData<>();
    public MutableLiveData<String> log = new MutableLiveData<>();
    public MutableLiveData<Bitmap> bm = new MutableLiveData<>();
    public MutableLiveData<Boolean> video = new MutableLiveData<>();
    public MutableLiveData<Integer> featureType = new MutableLiveData<>(1); // [MIAXIS: 0] [Other: 1]
    private String hostFeatureNameNow = "";
    public MutableLiveData<Integer> hostFeatureType = new MutableLiveData<>(1);
    public MutableLiveData<Integer> bufferId = new MutableLiveData<>(-1);
    public MutableLiveData<String> hostUserId = new MutableLiveData<>();
    public MutableLiveData<Boolean> lfd = new MutableLiveData<>(false);
    public MutableLiveData<Boolean> nfiq = new MutableLiveData<>(true);
    public MutableLiveData<Integer> nfiqLevel = new MutableLiveData<>(2);
    public MutableLiveData<Boolean> firstInit = new MutableLiveData<>(true);
    private MxImage templateMxImage;
    private int capacity = 1000;
    //The version number of the fingerprint module, the old version will be missing some new functions
    private String deviceVersion;
    private static final String DEVICE_PASS_LINE = "FPR-220K3-ISO_CDV3.0.4X";

    /**
     * Minimum acceptable number of fingerprint minutiae points
     */
    private static final int MIN_MINUTIAE_COUNT = 12;

    public void setFingerApi(FingerApi fingerApi) {
        mFingerDriverApi = fingerApi;
    }

    public JustouchFingerAPI getJustouchApi() {
        return mJustouchApi;
    }

    public void setJustouchApi(JustouchFingerAPI justouchApi) {
        mJustouchApi = justouchApi;
    }

    public void openDevice() {
        log.setValue(null);
        busy.setValue(true);
        executor.execute(() -> {
            int i = mFingerDriverApi.openDevice();
            if (i >= 0) {
                //get device version for test communication
                MxResult<String> version = mFingerDriverApi.getDeviceInfo();
                if (version.isSuccess()) {
                    deviceVersion = version.getData();
                }

                StringBuilder msg = new StringBuilder();
                opened.postValue(true);
                msg.append("[OPEN]\nSuccess");
                msg.append("\n\nDevice Version : ");
                msg.append(version.getData());
                log.postValue(msg.toString());
            } else {
                log.postValue("[OPEN]\nFailed\n" + i);
            }
            busy.postValue(false);
        });
    }

    public void closeDevice() {
        if (Boolean.FALSE.equals(opened.getValue()))
            log.postValue("[CLOSE]\nClosed, no need to close again");
        log.setValue(null);
        executor.execute(() -> {
            int i = mFingerDriverApi.closeDevice();
            if (i >= 0) {
                opened.postValue(false);
                log.postValue("[CLOSE]\nSuccess");
            } else {
                log.postValue("[CLOSE]\nFailed\n" + i);
            }
        });
    }

    public void getAlgorithmVersion() {
        log.setValue("[ALGORITHM VERSION]\nSuccess\n" + mJustouchApi.getFpAlgVersion());
    }

    public void getSDKVersion() {
        log.postValue("[SDK VERSION]\nSuccess\n" + mFingerDriverApi.getSDKVersion());
    }

    public void getLiveAlgVersion() {
        log.setValue("[FINGER LIVE ALG VERSION]\nSuccess\n" + FingerLiveApi.getAlgVersion());
    }

    public void getDeviceInfo() {
        log.setValue(null);
        executor.execute(() -> {
            MxResult<String> result = mFingerDriverApi.getDeviceInfo();
            if (result.isSuccess()) {
                log.postValue("[DEVICE VERSION]\nSuccess\n" + result.getData());
            } else {
                log.postValue("[DEVICE VERSION]\nFailed\n\n" + result.getCode() + "\n" + result.getMsg() + "\n" + result.getSw1());
            }
        });
    }

    public void getFinalImage() {
        log.setValue(null);
        executor.execute(() -> {
            busy.postValue(true);
            bm.postValue(null);
            templateMxImage = null;
            long st = System.currentTimeMillis();
            MxResult<MxImage> result = getImage();
            long getImageTime = System.currentTimeMillis();
            busy.postValue(false);
            if (result.isSuccess()) {
                log.postValue("[CAPTURE]\nSuccess\nTime: " + (getImageTime - st) + "ms");
            } else {
                log.postValue(transform("[CAPTURE]\nFailed", result));
            }
        });
    }

    private MxResult<MxImage> getImage() {
        //usb virtual serial port
        int nfiqLevel = 0;
        if (this.nfiqLevel.getValue() != null) nfiqLevel = this.nfiqLevel.getValue();
        CaptureConfig.Builder captureConfigBuilder = new CaptureConfig.Builder()
                .setNfiqLevel(Boolean.TRUE.equals(nfiq.getValue()) ? (nfiqLevel + 1) : 0)
                .setLfdLevel(Boolean.TRUE.equals(lfd.getValue()) ? 3 : 0)
                .setTimeout(CaptureConfig.DEFAULT_TIMEOUT)
                .setAreaScore(45);
        CaptureConfig captureConfig = captureConfigBuilder.build();

        MxResult<MxImage> result = mFingerDriverApi.getImage(captureConfig);
        if (result.isSuccess()) showFingerImage(result.getData());
        return result;

    }

    public void getCapacity() {
        log.setValue(null);
        executor.execute(() -> {
            MxResult<int[]> result = mFingerDriverApi.getStoreMaxNumber(null);
            if (result.isSuccess()) {
                capacity = result.getData()[1];
                log.postValue("[CAPACITY]\nSuccess\n" + result.getData()[0] + "/" + result.getData()[1]);
            } else {
                log.postValue("[CAPACITY]\nFailed\n\n" + result.getCode() + "\n" + result.getMsg() + "\n" + result.getSw1());
            }
        });
    }

    public void viewOn() {
        if (video.getValue() == null || !video.getValue()) {
            video.setValue(true);
            executor.execute(() -> {
                busy.postValue(true);
                log.postValue(null);
                bm.postValue(null);
                templateMxImage = null;
                while (video.getValue()) {
                    long st = System.currentTimeMillis();
                    int nfiqLevel = 0;
                    if (this.nfiqLevel.getValue() != null) nfiqLevel = this.nfiqLevel.getValue();
                    CaptureConfig.Builder captureConfigBuilder = new CaptureConfig.Builder()
                            .setNfiqLevel(Boolean.TRUE.equals(nfiq.getValue()) ? (nfiqLevel + 1) : 0)
                            .setLfdLevel(Boolean.TRUE.equals(lfd.getValue()) ? 3 : 0)
                            .setTimeout(CaptureConfig.DEFAULT_TIMEOUT)
                            .setAreaScore(45)
                            .setPreviewCallBack(previewCallBack);
                    CaptureConfig captureConfig = captureConfigBuilder.build();
                    MxResult<MxImage> result = mFingerDriverApi.getVideoImage(captureConfig);

                    if (result.getData() != null && result.getData().data != null) {
                        showFingerImage(result.getData());
                    }
                    if (result.isSuccess()) {
                        long imageQualityTime = System.currentTimeMillis();
                        int imageQuality = mJustouchApi.getImageQuality(result.getData().data, result.getData().width, result.getData().height);
                        long imageQualityTimeEnd = System.currentTimeMillis();
                        log.postValue("[VIDEO]\nSuccess\nImage Score: " + imageQuality + "\nArea : " +
                                result.getData().tag + "\n" + result.getMsg() + "\nQuality Time : " +
                                (imageQualityTimeEnd - imageQualityTime) + "ms\nAll Time : " +
                                (imageQualityTimeEnd - st) + "ms");
                    } else {
                        log.postValue(transform("[VIDEO]\nFailed", result));
                    }
                }
                busy.postValue(false);
            });
        }
    }

    public void viewOff() {
        if (video.getValue() != null && video.getValue()) {
            video.postValue(false);
        }
    }

    private final FpPreviewCallBack previewCallBack = (fingerApi, captureConfig, mxImage) -> showFingerImage(mxImage);

    private void showFingerImage(MxImage mxImage) {
        if (mxImage == null) {
            bm.postValue(null);
            templateMxImage = null;
        } else {
            templateMxImage = mxImage;
            byte[] imageDate = new byte[mxImage.width * mxImage.height + 1078];
            int raw2Bmp = mJustouchApi.convertRawToBMP(mxImage.data, mxImage.width, mxImage.height, imageDate);
            Bitmap bitmap = BitmapFactory.decodeByteArray(imageDate, 0, imageDate.length);
            bm.postValue(bitmap);
        }
    }

    public void detectFinger() {
        log.setValue(null);
        executor.execute(() -> {
            MxResult<Boolean> result = mFingerDriverApi.detectFinger();
            if (result.isSuccess()) {
                if (result.getData()) log.postValue("[DETECT FINGER]\nSuccess\nhas finger");
                else log.postValue("[DETECT FINGER]\nSuccess\nno finger");
            } else {
                log.postValue(transform("[DETECT FINGER]\nFailed", result));
            }
        });
    }

    public void enroll() {
        if (bufferId.getValue() == null || bufferId.getValue() < 0) {
            log.postValue("[ENROLL]\nFail\nPlease input buffer id");
            busy.postValue(false);
            return;
        }
        log.setValue(null);
        executor.execute(() -> {
            busy.postValue(true);
            bm.postValue(null);
            templateMxImage = null;
            long startTime = System.currentTimeMillis();
            MxResult<MxImage> getImage = getImage();
            long getImageTime = System.currentTimeMillis();
            if (getImage.isSuccess()) {
                MxResult<Boolean> result = mFingerDriverApi.enroll(1, bufferId.getValue(), false);
                long endTime = System.currentTimeMillis();
                if (result.isSuccess()) {
                    log.postValue("[ENROLL]\nSuccess\nCapture Time: " + (getImageTime - startTime) +
                            "ms\nEnroll Time: " + (endTime - getImageTime) + "ms");
                } else {
                    log.postValue(transform("[ENROLL]\nFail", result));
                }
            } else {
                log.postValue(transform("[ENROLL]\nFail", getImage));
            }
            busy.postValue(false);
        });
    }

    public void verify() {
        if (bufferId.getValue() == null || bufferId.getValue() < 0) {
            log.setValue("[VERIFY]\nFail\nPlease input buffer id");
            busy.setValue(false);
            return;
        }
        log.setValue(null);
        executor.execute(() -> {
            busy.postValue(true);
            bm.postValue(null);
            templateMxImage = null;
            long startTime = System.currentTimeMillis();
            MxResult<MxImage> getImage = getImage();
            long getImageTime = System.currentTimeMillis();
            if (getImage.isSuccess()) {
                MxResult<Boolean> result = mFingerDriverApi.verify(1, bufferId.getValue());
                long endTime = System.currentTimeMillis();
                if (result.isSuccess()) {
                    log.postValue("[VERIFY]\nSuccess\nCapture Time: " + (getImageTime - startTime) +
                            "ms\nVerify Time: " + (endTime - getImageTime) + "ms");
                } else {
                    log.postValue(transform("[VERIFY]\nFail", result));
                }
            } else {
                log.postValue(transform("[VERIFY]\nFail", getImage));
            }
            busy.postValue(false);
        });
    }

    public void search() {
        log.setValue(null);
        executor.execute(() -> {
            busy.postValue(true);
            bm.postValue(null);
            templateMxImage = null;
            long startTime = System.currentTimeMillis();
            MxResult<MxImage> getImage = getImage();
            long getImageTime = System.currentTimeMillis();
            if (getImage.isSuccess()) {
                MxResult<Integer> result = mFingerDriverApi.search(0, capacity);
                long endTime = System.currentTimeMillis();
                if (result.isSuccess()) {
                    log.postValue("[SEARCH]\nSuccess\nBufferId: " + result.getData() + "\nCapture Time: " + (getImageTime - startTime) +
                            "ms\nSearch Time: " + (endTime - getImageTime) + "ms");
                } else {
                    log.postValue(transform("[SEARCH]\nFail", result));
                }
            } else {
                log.postValue(transform("[SEARCH]\nFail", getImage));
            }
            busy.postValue(false);
        });
    }

    public void delete() {
        if (bufferId.getValue() == null || bufferId.getValue() < 0) {
            log.setValue("[REMOVE]\nFail\nPlease input buffer id");
            busy.setValue(false);
            return;
        }
        log.setValue(null);
        executor.execute(() -> {
            Log.d(TAG, "delete " + bufferId.getValue());
            MxResult<Boolean> result = mFingerDriverApi.fingerDelete(1, bufferId.getValue());

            if (result.isSuccess()) {
                log.postValue("[REMOVE]\nSuccess");
            } else {
                log.postValue(transform("[REMOVE]\nFail", result));
            }
        });
    }

    public void erase() {
        executor.execute(() -> {
            MxResult<Boolean> result = mFingerDriverApi.fingerErase();

            if (result.isSuccess()) {
                log.postValue("[CLEAR]\nSuccess");
            } else {
                log.postValue("[CLEAR]\nFail\n" + result.getCode() + "\n" + result.getMsg() + "\n" + result.getSw1());
            }
        });
    }

    public void upload() {
        if (bufferId.getValue() == null || bufferId.getValue() < 0) {
            log.setValue("[UPLOAD]\nFail\nPlease input buffer id");
            busy.setValue(false);
            return;
        }
        log.setValue(null);
        executor.execute(() -> {
            int featureType = 1;
            if (this.featureType.getValue() != null) featureType = this.featureType.getValue();
            Log.d(TAG, "[UPLOAD] featureType : " + featureType);
            MxResult<byte[]> result = mFingerDriverApi.uploadFeature(1, bufferId.getValue(), featureType);
            if (result.isSuccess()) {
                File file = new File(getApplication().getExternalFilesDir(null), "MODULE");
                if (!file.exists()) file.mkdirs();
                boolean save = FileUtils.writeFeatureToFile(result.getData(), file.getAbsolutePath(), "Type " + featureType + " BufferId " + bufferId.getValue() + " feature.txt");
                String filePath = file.getAbsolutePath() + "/Type " + featureType + " BufferId " + bufferId.getValue() + " feature.txt";
                log.postValue("[UPLOAD]\nSuccess\nSave Result : " + save + "\nFilePath : " + filePath);
            } else {
                log.postValue(transform("[UPLOAD]\nFail", result));
            }
        });
    }

    public void download() {
        if (bufferId.getValue() == null || bufferId.getValue() < 0) {
            log.setValue("[DOWNLOAD]\nFail\nPlease input buffer id");
            busy.setValue(false);
            return;
        }
        log.setValue(null);
        executor.execute(() -> {
            int featureType = 1;
            if (this.featureType.getValue() != null) featureType = this.featureType.getValue();
            Log.d(TAG, "[DOWNLOAD] featureType : " + featureType);
            byte[] feature = FileUtils.loadFileFeature(getApplication().getExternalFilesDir(null).getPath() + "/MODULE/" + "Type " + featureType + " BufferId " + bufferId.getValue() + " feature.txt");
            if (feature == null || feature.length < 512) {
                log.postValue("[DOWNLOAD]\nFail\nThe fingerprint feature file was not found");
                return;
            }
            MxResult<Boolean> result = mFingerDriverApi.downloadFeature(1, bufferId.getValue(), featureType, feature);

            if (result.isSuccess()) {
                log.postValue("[DOWNLOAD]\nSuccess");
            } else {
                log.postValue(transform("[DOWNLOAD]\nFail", result));
            }
        });
    }

    public void hostEnroll() {
        String userIdValue = hostUserId.getValue();
        if (userIdValue != null) userIdValue = userIdValue.trim();
        if (TextUtils.isEmpty(userIdValue)) {
            log.postValue("[HOST ENROLL]\nFail\nPlease input your id");
            busy.postValue(false);
            return;
        }
        assert userIdValue != null;
        final String userId = userIdValue.trim();
        executor.execute(() -> {
            if (bufferId.getValue() == null) bufferId.postValue(0);

            log.postValue("[HOST ENROLL]\nPlease wait...");
            busy.postValue(true);
            bm.postValue(null);
            templateMxImage = null;
            long start = System.currentTimeMillis();
            MxResult<MxImage> getImage = getImage();
            long getImageEndTime = System.currentTimeMillis();
            if (!getImage.isSuccess()) {
                log.postValue(transform("[HOST ENROLL]\nFail", getImage));
                busy.postValue(false);
                return;
            }
            byte[] tempFeature = new byte[DiskTemplates.TEMPLATE_LENGTH];
            int[] templateLength = new int[1];
            int result = createTemplate(getImage.getData().data, getImage.getData().width, getImage.getData().height, tempFeature, templateLength);
            if (result < 0) {
                log.postValue("[HOST ENROLL]\nFail\nGet new template failed!\nCode : " + result);
                busy.postValue(false);
                return;
            }
            int index = searchTemplates(tempFeature, mDiskTemplates.count(), mDiskTemplates.getAll());
            long timeEnd = System.currentTimeMillis();
            if (index >= 0) {
                String userIdTemp = mDiskTemplates.getId(index);
                log.postValue("[HOST ENROLL]\nFail\nThe fingerprint has been enrolled , Id is : " + userIdTemp);
                busy.postValue(false);
                return;
            }
            boolean addToDbSuccess = mDiskTemplates.put(userId, Arrays.copyOf(tempFeature, templateLength[0]));
            if (!addToDbSuccess) {
                log.postValue("[HOST ENROLL]\nFail\nThe id has been enrolled , Please re-enter id");
            } else {
                log.postValue("[HOST ENROLL]\nSuccess\nid : " + userId + "\nCapture Time : " + (getImageEndTime - start) + "ms\nEnroll Time : " + (timeEnd - getImageEndTime) + "ms");
            }
            busy.postValue(false);
        });
    }

    public void hostVerify() {
        String userIdValue = hostUserId.getValue();
        if (userIdValue != null) userIdValue = userIdValue.trim();
        if (TextUtils.isEmpty(userIdValue)) {
            log.postValue("[HOST VERIFY]\nFail\nPlease input your id");
            return;
        }
        assert userIdValue != null;
        final String userId = userIdValue.trim();
        byte[] selectTemplate = mDiskTemplates.get(userId);
        if (selectTemplate == null) {
            log.postValue("[HOST VERIFY]\nFail\nReason : Not found id : " + userId);
            return;
        }
        executor.execute(() -> {
            if (bufferId.getValue() == null) bufferId.postValue(0);
            log.postValue("[HOST VERIFY]\nPlease wait...");
            busy.postValue(true);
            bm.postValue(null);
            templateMxImage = null;
            long start = System.currentTimeMillis();
            MxResult<MxImage> getImage = getImage();
            long getImageEndTime = System.currentTimeMillis();
            if (!getImage.isSuccess()) {
                log.postValue(transform("[HOST VERIFY]\nFail", getImage));
                busy.postValue(false);
                return;
            }
            byte[] tempFeature = new byte[DiskTemplates.TEMPLATE_LENGTH];
            Log.d(TAG, "hostVerify createTemplate start");
            int result = createTemplate(getImage.getData().data, getImage.getData().width, getImage.getData().height, tempFeature, null);
            Log.d(TAG, "hostVerify createTemplate end");
            if (result < 0) {
                log.postValue("[HOST VERIFY]\nFail\nGet new template failed!\nCode : " + result);
                busy.postValue(false);
                return;
            }
            Log.d(TAG, "hostVerify compareTemplates start");
            int score = compareTemplates(selectTemplate, tempFeature);
            Log.d(TAG, "hostVerify compareTemplates end");
            long timeEnd = System.currentTimeMillis();

            if (score >= 45) {
                log.postValue("[HOST VERIFY]\nSuccess\nSimilar score : " + score + "\nCapture Time : " + (getImageEndTime - start) + "ms\nVerify Time : " + (timeEnd - getImageEndTime) + "ms");
            } else if (score >= 0) {
                log.postValue("[HOST VERIFY]\nFailed\nSimilar score : " + score + "\nCapture Time : " + (getImageEndTime - start) + "ms\nVerify Time : " + (timeEnd - getImageEndTime) + "ms");
            } else {
                log.postValue("[HOST VERIFY]\nError\nCode : " + score + "\nTime : " + (timeEnd - start) + "ms");
            }
            busy.postValue(false);
        });
    }

    public void hostSearch() {
        executor.execute(() -> {
            if (bufferId.getValue() == null) bufferId.postValue(0);
            log.postValue("[HOST SEARCH]\nPlease wait...");
            busy.postValue(true);
            bm.postValue(null);
            templateMxImage = null;
            long start = System.currentTimeMillis();
            MxResult<MxImage> getImage = getImage();
            long getImageEndTime = System.currentTimeMillis();
            if (!getImage.isSuccess()) {
                log.postValue(transform("[HOST SEARCH]\nFail", getImage));
                busy.postValue(false);
                return;
            }
            byte[] tempFeature = new byte[DiskTemplates.TEMPLATE_LENGTH];
            int result = createTemplate(getImage.getData().data, getImage.getData().width, getImage.getData().height, tempFeature, null);
            if (result < 0) {
                log.postValue("[HOST SEARCH]\nFail\nGet new template failed!\nCode : " + result);
                busy.postValue(false);
                return;
            }
            int index = searchTemplates(tempFeature, mDiskTemplates.count(), mDiskTemplates.getAll());
            long timeEnd = System.currentTimeMillis();
            if (index >= 0) {
                String id = mDiskTemplates.getId(index);
                log.postValue("[HOST SEARCH]\nSuccess\nUser Id : " + id + "\nCapture Time : " + (getImageEndTime - start) + "ms\nSearch Time : " + (timeEnd - getImageEndTime) + "ms");
            } else {
                log.postValue("[HOST SEARCH]\nFailed\nThe finger is not enrolled\nCapture Time : " + (getImageEndTime - start) + "ms\nSearch Time : " + (timeEnd - getImageEndTime) + "ms");
            }
            busy.postValue(false);
        });
    }

    private int compareTemplates(byte[] data, byte[] dataAnother) {
        if (hostFeatureType.getValue() == null) hostFeatureType.postValue(0);
        if (hostFeatureType.getValue() == 0) {
            Log.d(TAG, "compareTemplatesMIAIXS");
            return mJustouchApi.compareTemplatesMIAIXS(data, dataAnother);
        } else if (hostFeatureType.getValue() == 1) {
            Log.d(TAG, "compareTemplatesISO");
            return mJustouchApi.compareTemplatesISO(data, dataAnother);
        } else if (hostFeatureType.getValue() == 2) {
            Log.d(TAG, "compareTemplatesISO2011");
            return mJustouchApi.compareTemplatesISO2011(data, dataAnother);
        } else if (hostFeatureType.getValue() == 3) {
            Log.d(TAG, "compareTemplatesANSI");
            return mJustouchApi.compareTemplatesANSI(data, dataAnother);
        } else {
            Log.d(TAG, "compareTemplatesANSI2009");
            return mJustouchApi.compareTemplatesANSI2009(data, dataAnother);
        }
    }

    private int createTemplate(byte[] data, int width, int height, byte[] newTemplate, int[] length) {
        if (hostFeatureType.getValue() == null) hostFeatureType.postValue(0);
        if (hostFeatureType.getValue() == 0) {
            Log.d(TAG, "createTemplateMIAIXS");
            return mJustouchApi.createTemplateMIAIXS(data, width, height, MIN_MINUTIAE_COUNT, newTemplate, length);
        } else if (hostFeatureType.getValue() == 1) {
            Log.d(TAG, "createTemplateISO");
            return mJustouchApi.createTemplateISO(data, width, height, MIN_MINUTIAE_COUNT, newTemplate, true, length);
        } else if (hostFeatureType.getValue() == 2) {
            Log.d(TAG, "createTemplateISO2011");
            return mJustouchApi.createTemplateISO2011(data, width, height, MIN_MINUTIAE_COUNT, newTemplate, true, length);
        } else if (hostFeatureType.getValue() == 3) {
            Log.d(TAG, "createTemplateANSI");
            return mJustouchApi.createTemplateANSI(data, width, height, MIN_MINUTIAE_COUNT, newTemplate, true, length);
        } else {
            Log.d(TAG, "createTemplateANSI2009");
            return mJustouchApi.createTemplateANSI2009(data, width, height, MIN_MINUTIAE_COUNT, newTemplate, length);
        }
    }

    private int createTemplate(int featureType, byte[] data, int width, int height, byte[] newTemplate, boolean ex, int[] length) {
        if (featureType == 0) {
            Log.d(TAG, "exportAsTemplate createTemplateMIAIXS");
            return mJustouchApi.createTemplateMIAIXS(data, width, height, MIN_MINUTIAE_COUNT, newTemplate, length);
        } else if (featureType == 1) {
            Log.d(TAG, "exportAsTemplate createTemplateISO");
            return mJustouchApi.createTemplateISO(data, width, height, MIN_MINUTIAE_COUNT, newTemplate, ex, length);
        } else if (featureType == 2) {
            Log.d(TAG, "exportAsTemplate createTemplateISO2011");
            return mJustouchApi.createTemplateISO2011(data, width, height, MIN_MINUTIAE_COUNT, newTemplate, ex, length);
        } else if (featureType == 3) {
            Log.d(TAG, "exportAsTemplate createTemplateANSI");
            return mJustouchApi.createTemplateANSI(data, width, height, MIN_MINUTIAE_COUNT, newTemplate, ex, length);
        } else {
            Log.d(TAG, "exportAsTemplate createTemplateANSI2009");
            return mJustouchApi.createTemplateANSI2009(data, width, height, MIN_MINUTIAE_COUNT, newTemplate, length);
        }
    }

    private int searchTemplates(byte[] templateToSearch, int numberOfDbTemplates, byte[] arrayOfDbTemplates) {
        if (hostFeatureType.getValue() == null) hostFeatureType.postValue(0);
        if (hostFeatureType.getValue() == 0) {
            Log.d(TAG, "searchTemplatesMIAIXS");
            return mJustouchApi.searchTemplatesMIAIXS(templateToSearch, numberOfDbTemplates, arrayOfDbTemplates);
        } else if (hostFeatureType.getValue() == 1) {
            Log.d(TAG, "searchTemplatesISO");
            return mJustouchApi.searchTemplatesISO(templateToSearch, numberOfDbTemplates, arrayOfDbTemplates);
        } else if (hostFeatureType.getValue() == 2) {
            Log.d(TAG, "searchTemplatesISO2011");
            return mJustouchApi.searchTemplatesISO2011(templateToSearch, numberOfDbTemplates, arrayOfDbTemplates);
        } else if (hostFeatureType.getValue() == 3) {
            Log.d(TAG, "searchTemplatesANSI");
            return mJustouchApi.searchTemplatesANSI(templateToSearch, numberOfDbTemplates, arrayOfDbTemplates);
        } else {
            Log.d(TAG, "searchTemplatesANSI2009");
            return mJustouchApi.searchTemplatesANSI2009(templateToSearch, numberOfDbTemplates, arrayOfDbTemplates);
        }
    }

    public void hostRemove() {
        String userIdValue = hostUserId.getValue();
        if (userIdValue != null) userIdValue = userIdValue.trim();
        if (TextUtils.isEmpty(userIdValue)) {
            log.postValue("[HOST REMOVE]\nFail\nPlease input you id");
            return;
        }
        assert userIdValue != null;
        final String userId = userIdValue.trim();
        busy.postValue(true);
        boolean delete = mDiskTemplates.delete(userId);
        if (delete) {
            log.postValue("[HOST REMOVE]\nSuccess\nRemoved User Id: " + userId);
        } else {
            log.postValue("[HOST REMOVE]\nFailed\nNot found User Id: " + userId);
        }
        busy.postValue(false);
    }

    public void hostClear(String typeName) {
        executor.execute(() -> {
            mDiskTemplates.clear();
            log.postValue("[HOST CLEAR]\nSuccess\nCleared all " + typeName + " template");
        });
    }

    public void hostShowDB() {
        log.postValue("[HOST DB SHOW]\nSuccess\nEnrolled Users: " + mDiskTemplates.getIds());
    }

    public void changeAlgorithm(String typeName) {
        if (hostFeatureNameNow.equals(typeName)) return;
        hostFeatureNameNow = typeName;
        Log.d(TAG, "changeAlgorithm : " + typeName);
        File file = new File(getApplication().getExternalFilesDir(null), typeName);
        if (!file.exists()) {
            if (!file.mkdirs()) {
                log.postValue("Init database error !");
                return;
            }
        }
        int templateCount = mDiskTemplates.refreshTemplatesFromFile(file.getAbsolutePath());
        if (templateCount >= 0) {
            log.postValue("Init database successful!\nFeatureType : " + typeName + "\nCount :" + templateCount + "/" + DiskTemplates.MAX_FINGER_COUNT + "\nFile location : " + file.getAbsolutePath());
        } else {
            log.postValue("Init database error !");
        }
    }

    public void exportAsTemplate(int featureType, String featureTypeName) {
        log.setValue(null);
        if (templateMxImage == null) {
            log.postValue("[GET TEMPLATE DATA]\nFailed\nPlease get image at first !");
            return;
        }
        executor.execute(() -> {
            busy.postValue(true);
            byte[] template = new byte[DiskTemplates.TEMPLATE_LENGTH];
            int[] templateLength = new int[1];
            int result = createTemplate(featureType, templateMxImage.data, templateMxImage.width, templateMxImage.height, template, false, templateLength);
            if (result == 0) {
                File file = new File(getApplication().getExternalFilesDir(null), "EXPORT");
                if (!file.exists()) file.mkdirs();
                String filePath = file.getAbsolutePath() + "/Template_" + featureTypeName + ".fmr";
                Log.d(TAG, "exportAsTemplate : " + filePath);
                String path = FileUtils.saveFile(filePath, template, templateLength[0]);
                log.postValue("[GET TEMPLATE DATA]\nSuccess\nFile Size : " + templateLength[0] + "\nFilePath : " + path);
            } else {
                log.postValue("[GET TEMPLATE DATA]\nFailed\nCode : " + result);
            }
            busy.postValue(false);
        });
    }

    public void exportAsImage(int imageType, String imageName) {
        log.setValue(null);
        if (templateMxImage == null) {
            log.postValue("[GET IMAGE DATA]\nFailed\nPlease get image at first !");
            return;
        }
        executor.execute(() -> {
            busy.postValue(true);
            long result = -99999;
            byte[] imageData = new byte[0];
            int[] imageLen = new int[1];
            String suffix = "";
            long startTime = System.currentTimeMillis();
            if (imageType == 0) {
                //bmp
                suffix = ".bmp";
                imageData = new byte[templateMxImage.width * templateMxImage.height + 1087];
                result = mJustouchApi.convertRawToBMP(templateMxImage.data, templateMxImage.width, templateMxImage.height, imageData);
                imageLen[0] = imageData.length;
            } else if (imageType == 1) {
                //raw
                suffix = ".raw";
                result = 0;
                imageData = templateMxImage.data;
                imageLen[0] = imageData.length;
            } else if (imageType == 2) {
                suffix = ".jpeg2000";
                imageData = new byte[20 * 1024];
                Log.d(TAG, "compressJPEG2000 start");
                result = mJustouchApi.compressJPEG2000(templateMxImage.data, templateMxImage.width, templateMxImage.height,
                        500, 10, imageData, imageLen);
                Log.d(TAG, "compressJPEG2000 end");
            } else if (imageType == 3) {
                suffix = ".wsq";
                imageData = new byte[20 * 1024];
                result = mJustouchApi.compressWSQ(templateMxImage.data, templateMxImage.width, templateMxImage.height,
                        500, 6, imageData, imageLen);
            }
            if (result == 0) {
                File file = new File(getApplication().getExternalFilesDir(null), "EXPORT");
                if (!file.exists()) file.mkdirs();
                String filePath = file.getAbsolutePath() + "/Image_" + imageName + suffix;
                String path = FileUtils.saveFile(filePath, imageData, imageLen[0]);
                log.postValue("[GET IMAGE DATA]\nSuccess\nTime : " + (System.currentTimeMillis() - startTime) + "ms\nFile Size : " + imageLen[0] + "\nFilePath : " + path);
            } else {
                log.postValue("[GET IMAGE DATA]\nFailed\nCode : " + result);
            }
            busy.postValue(false);
        });
    }

    public void exportAsFIR2005(int firType, String firName) {
        log.setValue(null);
        if (templateMxImage == null) {
            log.postValue("[GET FIR DATA]\nFailed\nPlease get image at first !");
            return;
        }
        executor.execute(() -> {
            busy.postValue(true);
            long result = -99999;
            byte[] firData = new byte[40 * 1024];
            int[] firLen = new int[1];
            long start = System.currentTimeMillis();
            long endTime = 0;
            if (firType == 0) {
                //jpeg2000
                //Compressed ratio [5, 15]
                result = mJustouchApi.makeFIR(templateMxImage.data, templateMxImage.width, templateMxImage.height,
                        ISOANSI.TYPE_J2K, 6, firData, firLen);
                endTime = System.currentTimeMillis();
            } else if (firType == 1) {
                //wsq
                //Compressed ratio [5, 15]
                result = mJustouchApi.makeFIR(templateMxImage.data, templateMxImage.width, templateMxImage.height,
                        ISOANSI.TYPE_WSQ, 6, firData, firLen);
                endTime = System.currentTimeMillis();
            }
            if (result == 0) {
                File file = new File(getApplication().getExternalFilesDir(null), "EXPORT");
                if (!file.exists()) file.mkdirs();
                String filePath = file.getAbsolutePath() + "/FIR_" + firName + "(2005).fir";
                String path = FileUtils.saveFile(filePath, firData, firLen[0]);
                log.postValue("[GET FIR DATA]\nSuccess\nFile Size : " + firLen[0] + "\nTime: " + (endTime - start) + "ms\nFilePath : " + path);
            } else {
                log.postValue("[GET FIR DATA]\nFailed\nCode : " + result);
            }
            busy.postValue(false);
        });
    }

    public void exportAsFIR2011(int firType, String firName) {
        log.setValue(null);
        if (templateMxImage == null) {
            log.postValue("[GET FIR DATA]\nFailed\nPlease get image at first !");
            return;
        }
        executor.execute(() -> {
            busy.postValue(true);
            long result = -99999;
            byte[] firData = new byte[40 * 1024];
            int[] firLen = new int[1];
            long start = System.currentTimeMillis();
            long endTime = 0;
            if (firType == 0) {
                //jpeg2000
                //Compressed ratio [5, 15]
                result = mJustouchApi.makeFIR2011(templateMxImage.data, templateMxImage.width, templateMxImage.height,
                        ISOANSI.TYPE_J2K, 6, firData, firLen);
                endTime = System.currentTimeMillis();
            } else if (firType == 1) {
                //wsq
                //Compressed ratio [5, 15]
                result = mJustouchApi.makeFIR2011(templateMxImage.data, templateMxImage.width, templateMxImage.height,
                        ISOANSI.TYPE_WSQ, 6, firData, firLen);
                endTime = System.currentTimeMillis();
            }
            if (result == 0) {
                File file = new File(getApplication().getExternalFilesDir(null), "EXPORT");
                if (!file.exists()) file.mkdirs();
                String filePath = file.getAbsolutePath() + "/FIR_" + firName + "(2011).fir";
                String path = FileUtils.saveFile(filePath, firData, firLen[0]);
                log.postValue("[GET FIR DATA]\nSuccess\nFile Size : " + firLen[0] + "\nTime: " + (endTime - start) + "ms\nFilePath : " + path);
            } else {
                log.postValue("[GET FIR DATA]\nFailed\nCode : " + result);
            }
            busy.postValue(false);
        });
    }

    public void nfiq() {
        log.setValue(null);
        if (templateMxImage == null) {
            log.postValue("[NFIQ]\nFailed\nPlease get image at first !");
            return;
        }
        executor.execute(() -> {
            busy.postValue(true);
            Log.d(TAG, "width: " + templateMxImage.width + " height: " + templateMxImage.height);
            int nfiq = mJustouchApi.getNFIQ(templateMxImage.data, templateMxImage.width, templateMxImage.height);
            if (nfiq >= 1 && nfiq <= 5) {
                String[] NFIQLevel = {"excellent", "veryGood", "good", "fair", "poor"};
                log.postValue("[NFIQ]\nSuccess\nCurrent image's NFIQ  : " + NFIQLevel[nfiq - 1] + " (" + nfiq + ")");
            } else {
                log.postValue("[NFIQ]\nFailed\nCode : " + nfiq);
            }
            busy.postValue(false);
        });
    }

    public void minutae() {
        log.setValue(null);
        if (templateMxImage == null) {
            log.postValue("[MINUTAE]\nFailed\nPlease get image at first !");
            return;
        }
        executor.execute(() -> {
            busy.postValue(true);
            byte[] img2 = new byte[templateMxImage.data.length * 3];
            System.arraycopy(templateMxImage.data, 0, img2, 0, templateMxImage.data.length);
            int result = mJustouchApi.drawPointImg(img2, templateMxImage.width, templateMxImage.height);
            if (result == 0) {
                byte[] imageDate = new byte[img2.length + 1078];
                int raw2Bmp = mJustouchApi.convertRawToBMPRGB(img2, templateMxImage.width, templateMxImage.height, imageDate);
                Bitmap bitmap = BitmapFactory.decodeByteArray(imageDate, 0, imageDate.length);
                bm.postValue(bitmap);
                templateMxImage = null;
                log.postValue("[MINUTAE]\nSuccess");
            } else {
                log.postValue("[MINUTAE]\nFailed\nCode : " + result);
            }
            busy.postValue(false);
        });
    }

    private String transform(String tag, MxResult<?> result) {
        StringBuilder msg = new StringBuilder();
        msg.append(tag).append("\n");
        if (result.getCode() == MxErrorCode.ACQUISITION_TIMEOUT.getCode()) {
            msg.append("Timeout");
        } else if (result.getCode() == MxErrorCode.LATENT_INITIALIZATION_EXCEPTION.getCode()) {
            msg.append("Latent library init failed");
        } else if (result.getCode() == MxErrorCode.LATENT_EXCEPTION.getCode()) {
            msg.append("Latent reject");
        } else if (result.getCode() == MxErrorCode.NFIQ_EXCEPTION.getCode()) {
            msg.append("NFIQ reject");
            msg.append("\nPlease clean the scanner surface and place your finger in the center of the scanner surface.");
        } else if (result.getCode() == MxErrorCode.LFD_EXCEPTION.getCode()) {
            msg.append("LFD reject");
        } else if (result.getCode() == MxErrorCode.AREA_EXCEPTION.getCode()) {
            msg.append("Area reject");
            msg.append("\nPlace your finger in the center of the scanner surface.");
        } else if (result.getCode() == MxErrorCode.INSTRUCTION_EXECUTION_EXCEPTION.getCode()) {
            if (result.getSw1() == 1) {
                msg.append("operation failed");
            } else if (result.getSw1() == 41) {
                msg.append("Instruction timeout");
            } else if (result.getSw1() == 70) {
                msg.append("Failed to synthesize template");
            } else if (result.getSw1() == 71) {
                msg.append("Search failed");
            } else if (result.getSw1() == 72) {
                msg.append("Incorrect Buffer ID value");
            } else if (result.getSw1() == 73) {
                msg.append("invalid Buffer ID");
            } else if (result.getSw1() == 74) {
                msg.append("A template already exists at the Buffer ID");
            } else if (result.getSw1() == 75) {
                msg.append("No template exists at the Buffer ID");
            } else if (result.getSw1() == 76) {
                msg.append("The fingerprint is already enrolled");
            } else if (result.getSw1() == 77) {
                msg.append("No free Buffer ID");
            } else {
                msg.append(result.getSw1());
            }
        } else {
            msg.append(result.getCode());
            msg.append("\n");
            msg.append(result.getMsg());
            msg.append("\n");
            msg.append(result.getSw1());
        }
        return msg.toString();
    }
}