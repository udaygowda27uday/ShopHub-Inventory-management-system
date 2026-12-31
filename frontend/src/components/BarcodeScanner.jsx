
import { useState, useEffect, useRef } from 'react';
import {
  BrowserCodeReader,
  BrowserMultiFormatReader
} from '@zxing/browser';

export default function BarcodeScanner({ onScan, onClose }) {
  const videoRef = useRef(null);
  const readerRef = useRef(null);
  const onScanRef = useRef(onScan);

  const [error, setError] = useState('');
  const [scanning, setScanning] = useState(false);

  useEffect(() => {
    onScanRef.current = onScan;
  }, [onScan]);

  useEffect(() => {
    let active = true;
    const reader = new BrowserMultiFormatReader();
    readerRef.current = reader;

    async function startScanner() {
      try {
        const devices =
          await BrowserCodeReader.listVideoInputDevices();

        if (!active) return;

        if (!devices.length) {
          setError('No camera found. Please connect a camera.');
          return;
        }

        const deviceId = devices[0].deviceId;

        setScanning(true);

        await reader.decodeFromVideoDevice(
          deviceId,
          videoRef.current,
          (result, err) => {
            if (!active) return;

            if (result) {
              active = false;
              reader.reset();
              onScanRef.current(result.getText());
            }

            // Ignore normal barcode detection errors.
            if (err && err.name !== 'NotFoundException') {
              // Continue scanning.
            }
          }
        );
      } catch (e) {
        if (active) {
          setScanning(false);
          setError('Unable to start camera: ' + e.message);
        }
      }
    }

    startScanner();

    return () => {
      active = false;
      reader.reset();
    };
  }, []);

  return (
    <div className="fixed inset-0 bg-black bg-opacity-60 flex items-center justify-center z-50">
      <div className="bg-white rounded-xl p-6 max-w-md w-full">
        <div className="flex justify-between items-center mb-4">
          <h2 className="text-xl font-semibold">Scan Barcode</h2>

          <button
            onClick={onClose}
            className="text-gray-500 hover:text-gray-700 text-2xl"
          >
            &times;
          </button>
        </div>

        {error && (
          <p className="text-red-600 mb-3">{error}</p>
        )}

        {scanning && (
          <p className="text-gray-500 text-sm mb-2">
            Point camera at barcode...
          </p>
        )}

        <video
          ref={videoRef}
          className="w-full rounded-lg border"
          style={{ minHeight: 240 }}
          muted
          playsInline
        />

        <button
          onClick={onClose}
          className="mt-4 w-full bg-gray-200 text-gray-700 py-2 rounded-lg hover:bg-gray-300"
        >
          Cancel
        </button>
      </div>
    </div>
  );
}
