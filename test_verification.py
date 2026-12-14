"""Regression tests: corrupt exported evidence must not receive a PASS."""
import csv
import json
import pathlib
import tempfile
import unittest

from analyze_enhanced import verify_calibration, verify_network_rate
from verify_results import read, verify_metrics


class VerificationTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.folder = pathlib.Path(self.temp.name)
        self.metrics = dict(last_update_s='86400', hosts='1', vms='1', created_vms='1',
                            slatah='0', pdm='0', slav='0', overall_sla='0', esv_kwh='0',
                            mean_active_hosts='1', energy_kwh=str(92.6 * 24 / 1000))
        # A G4 host stays at 20% utilization (744 of 3720 MIPS) for one day.
        self.write('vm_state.csv', [dict(vm_id=0, time_s=t, allocated_mips=744,
                    requested_mips=744, in_migration='false') for t in (0, 300, 86400)])
        self.write('host_state.csv', [dict(host_id=0, time_s=t, allocated_mips=744,
                    requested_mips=744, active='true') for t in (0, 300, 86400)])
        self.write('timeseries.csv', [dict(time_s=t, energy_kwh=92.6*t/3600000)
                                      for t in (0, 300, 86400)])
        self.write('energy_intervals.csv', [dict(host_id=0, start_s=a, end_s=b,
                    from_utilization=.2, to_utilization=.2, from_on='true', to_on='true',
                    energy_j=92.6*(b-a), power_model='PowerModelSpecPowerHpProLiantMl110G4Xeon3040')
                    for a,b in ((0,300),(300,86400))])

    def write(self, filename, rows):
        with (self.folder/filename).open('w', newline='', encoding='utf-8') as stream:
            writer = csv.DictWriter(stream, fieldnames=list(rows[0]))
            writer.writeheader()
            writer.writerows(rows)

    def verify(self, strict=True):
        counts = {}
        verify_metrics(self.folder, self.metrics, strict=strict, checks=counts)
        return counts

    def test_analytic_full_day_passes(self):
        self.assertEqual(self.verify()['energy_intervals_checked'], 2)

    def test_missing_initial_vm_sample_fails(self):
        self.write('vm_state.csv', read(self.folder/'vm_state.csv')[1:])
        with self.assertRaisesRegex(AssertionError, 'history start'):
            self.verify()

    def test_missing_final_host_sample_fails_but_legacy_is_supported(self):
        self.write('host_state.csv', read(self.folder/'host_state.csv')[:-1])
        with self.assertRaisesRegex(AssertionError, 'history end'):
            self.verify()
        self.verify(strict=False)

    def test_out_of_order_history_fails(self):
        rows = read(self.folder/'vm_state.csv')
        rows[0], rows[1] = rows[1], rows[0]
        self.write('vm_state.csv', rows)
        with self.assertRaisesRegex(AssertionError, 'history order'):
            self.verify()

    def test_nonfinite_demand_fails(self):
        rows = read(self.folder/'vm_state.csv')
        rows[0]['requested_mips'] = 'NaN'
        self.write('vm_state.csv', rows)
        with self.assertRaises(AssertionError):
            self.verify()

    def test_matching_but_wrong_energy_exports_fail(self):
        self.metrics['energy_kwh'] = str(float(self.metrics['energy_kwh'])*1.1)
        rows = read(self.folder/'timeseries.csv')
        for row in rows:
            row['energy_kwh'] = str(float(row['energy_kwh'])*1.1)
        self.write('timeseries.csv', rows)
        with self.assertRaisesRegex(AssertionError, 'independent energy total'):
            self.verify()

    def test_wrong_interval_energy_fails(self):
        rows = read(self.folder/'energy_intervals.csv')
        rows[0]['energy_j'] = '1'
        self.write('energy_intervals.csv', rows)
        with self.assertRaisesRegex(AssertionError, 'interval energy'):
            self.verify()

    def test_missing_initial_energy_interval_fails(self):
        self.write('energy_intervals.csv', read(self.folder/'energy_intervals.csv')[1:])
        with self.assertRaisesRegex(AssertionError, 'interval continuity'):
            self.verify()

    def test_overlapping_energy_intervals_fail(self):
        rows = read(self.folder/'energy_intervals.csv')
        rows[1]['start_s'] = '299'
        self.write('energy_intervals.csv', rows)
        with self.assertRaisesRegex(AssertionError, 'interval continuity'):
            self.verify()

    def test_training_test_day_leakage_fails(self):
        (self.folder/'results').mkdir()
        (self.folder/'results/calibration_selection.json').write_text(
            json.dumps(dict(training_day='20110322')), encoding='utf-8')
        rows = [dict(group='enh_train_base', day='20110322'),
                dict(group='enh_main', day='20110322')]
        with self.assertRaisesRegex(AssertionError, 'training/test overlap'):
            verify_calibration(self.folder, rows)

    def test_network_rate_must_respect_endpoint_reservations(self):
        reservation = dict(source_used_bw_kbps='700', target_used_bw_kbps='500',
            vm_bw_kbps='100', source_uplink_kbps='1000', target_uplink_kbps='1000',
            links='host0;host1;rack0;rack1;core', rate_kbps='400')
        vm = dict(vm_bw_kbps='100')
        params = {'network.host.migration.share':'0.5','network.tor.kbps':'10000',
                  'network.core.kbps':'500'}
        verify_network_rate(reservation, vm, params, self.folder)
        reservation['rate_kbps'] = '500'
        with self.assertRaisesRegex(AssertionError, 'bandwidth bounded'):
            verify_network_rate(reservation, vm, params, self.folder)


if __name__ == '__main__':
    unittest.main()
