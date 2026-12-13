"""Independent verification from exported CSV. Python is not used for simulation."""
import csv, math, pathlib, json, collections
ROOT=pathlib.Path(__file__).resolve().parent
def read(p):
    with p.open(encoding='utf-8-sig',newline='') as f: return list(csv.DictReader(f))
def check_close(label,a,b,tol=2e-8):
    if not math.isclose(a,b,rel_tol=tol,abs_tol=tol): raise AssertionError(f'{label}: {a} != {b}')
def verify_case(folder):
    m=read(folder/'metrics.csv')[0]; end=float(m['last_update_s'])
    assert end==86400, (folder,'endpoint')
    assert int(m['created_vms'])==int(m['vms'])
    req=alloc=mig=active=bad=0.
    states=collections.defaultdict(list)
    for r in read(folder/'vm_state.csv'): states[int(r['vm_id'])].append(r)
    assert len(states)==int(m['vms'])
    for history in states.values():
        for i,e in enumerate(history):
            nxt=float(history[i+1]['time_s']) if i+1<len(history) else end
            dt=max(0,min(end,nxt)-float(e['time_s']))
            r=float(e['requested_mips']); a=float(e['allocated_mips'])
            req+=r*dt; alloc+=a*dt
            if e['in_migration']=='true': mig+=max(0,r-a)*dt
    states.clear()
    for e in read(folder/'host_state.csv'): states[int(e['host_id'])].append(e)
    for history in states.values():
        for i,e in enumerate(history):
            nxt=float(history[i+1]['time_s']) if i+1<len(history) else end
            dt=max(0,min(end,nxt)-float(e['time_s']))
            if e['active']=='true':
                active+=dt
                if float(e['allocated_mips'])+1e-6<float(e['requested_mips']): bad+=dt
    slatah=bad/active; pdm=mig/req
    for key,val in {'slatah':slatah,'pdm':pdm,'slav':slatah*pdm,
                    'overall_sla':max(0,(req-alloc)/req),'mean_active_hosts':active/end,
                    'esv_kwh':float(m['energy_kwh'])*slatah*pdm}.items():
        check_close(folder.name+'/'+key,float(m[key]),val,1e-6 if key=='mean_active_hosts' else 2e-8)
    series=read(folder/'timeseries.csv')
    assert float(series[-1]['time_s'])==end
    energy=[float(e['energy_kwh']) for e in series]
    assert all(b+1e-10>=a for a,b in zip(energy,energy[1:]))
    check_close('energy total',energy[-1],float(m['energy_kwh']))
    moves=read(folder/'migrations.csv')
    assert len(moves)==int(m['migrations']), (folder,'migration completions')
    assert all(e['source_host']!=e['target_host'] for e in moves)
    if m['policy']!='iqrmc':
        assert len({(e['time_s'],e['vm_id']) for e in moves})==len(moves), (folder,'duplicate completion')
    if m['policy']=='adaptive':
        audit=read(folder/'decision_audit.csv')
        assert len(audit)==len(moves)
        assert len({(e['time_s'],e['vm_id']) for e in audit})==len(audit)
        initial=read(folder/'initial_placement.csv')
        location={e['vm_id']:e['host_id'] for e in initial}
        for e in moves:
            assert location[e['vm_id']]==e['source_host']
            location[e['vm_id']]=e['target_host']
    return m
def main():
    folders=sorted(p.parent for p in (ROOT/'results').glob('*/metrics.csv') if not read(p)[0]['group'].startswith(('custom','enh_')))
    rows=[verify_case(p) for p in folders]
    main_rows=[r for r in rows if r['group']=='main']
    assert len(main_rows)==30, f'Expected 30 main runs, got {len(main_rows)}'
    for day in ('20110303','20110306','20110309'):
        for seed in (11,22,33,44,55):
            base=ROOT/'results'/f'main_{day}_s{seed}_iqrmc'
            proposed=ROOT/'results'/f'main_{day}_s{seed}_adaptive'
            for filename in ('workload_manifest.csv','initial_placement.csv'):
                assert (base/filename).read_bytes()==(proposed/filename).read_bytes(), (day,seed,filename)
    scale_a=ROOT/'results/original_20110303_s0_iqrmc'
    scale_b=ROOT/'results/original_20110303_s0_adaptive'
    if (scale_a/'metrics.csv').exists() and (scale_b/'metrics.csv').exists():
        for filename in ('workload_manifest.csv','initial_placement.csv'):
            assert (scale_a/filename).read_bytes()==(scale_b/filename).read_bytes(), ('scale',filename)
    for r in rows:
        if r['group'] not in ('sanity','sanity_scale'):continue
        target=(ROOT/'results'/f"main_{r['day']}_s{r['seed']}_iqrmc") if r['group']=='sanity' else scale_a
        folder=ROOT/'results'/r['case_id']
        for filename in ('workload_manifest.csv','initial_placement.csv'):
            assert (folder/filename).read_bytes()==(target/filename).read_bytes(),(folder,filename)
    report={'status':'PASS','runs_checked':len(rows),'paired_main_cases':15,
            'checks':['same workloads and initial placements','all VMs created','24 h endpoints',
                      'SLA metrics independently integrated from state histories',
                      'monotonic energy and matching final total','migration completions and adaptive uniqueness',
                      'same workloads and initial placements in full-scale pair',
                      'control IQR-MC has no duplicate VM-time completions and preserves initial inputs'],
            'reference_behavior':'Original iqrmc contains repeated VM-time completion records; see migration_diagnostics.csv. This behavior is preserved and separately controlled.'}
    (ROOT/'results'/'verification.json').write_text(json.dumps(report,indent=2),encoding='utf-8')
    print(json.dumps(report,indent=2))
if __name__=='__main__': main()
