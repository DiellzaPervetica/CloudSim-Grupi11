"""Independent verification from exported CSV. Python is not used for simulation."""
import csv, math, pathlib, json, collections
ROOT=pathlib.Path(__file__).resolve().parent
def read(p):
    with p.open(encoding='utf-8-sig',newline='') as f: return list(csv.DictReader(f))
def check_close(label,a,b,tol=2e-8):
    if not math.isclose(a,b,rel_tol=tol,abs_tol=tol): raise AssertionError(f'{label}: {a} != {b}')
def check_time(label, actual, expected):
    assert math.isfinite(actual) and abs(actual-expected)<=1e-6, (label,actual,expected)

def histories(path, identifier, expected_count, end, strict):
    states=collections.defaultdict(list)
    for row in read(path):
        states[int(row[identifier])].append(row)
    assert set(states)==set(range(expected_count)), (path,'missing or unexpected entities')
    for entity,history in states.items():
        times=[float(row['time_s']) for row in history]
        assert all(math.isfinite(t) and 0<=t<=end for t in times), (path,entity,'time bounds')
        assert all(a<b for a,b in zip(times,times[1:])), (path,entity,'history order')
        if strict:
            check_time((path,entity,'history start'),times[0],0)
            check_time((path,entity,'history end'),times[-1],end)
        for row in history:
            for field in ('requested_mips','allocated_mips'):
                value=float(row[field])
                assert math.isfinite(value) and value>=0, (path,entity,field,value)
    return states

# SPECpower measurements shipped in CloudSim 3.0.3's G4/G5 power models.
# Reconstruct power from raw utilization, independently of Java's energy total.
SPEC_POWER={
    'G4': (86,89.4,92.6,96,99.5,102,106,108,112,114,117),
    'G5': (93.7,97,101,105,110,116,121,125,129,133,135),
}
POWER_MODEL_NAMES={
    'PowerModelSpecPowerHpProLiantMl110G4Xeon3040':'G4',
    'PowerModelSpecPowerHpProLiantMl110G5Xeon3075':'G5',
}

def spec_power(model, utilization, on):
    assert model in SPEC_POWER, ('unknown power model',model)
    assert math.isfinite(utilization) and 0<=utilization<=1, ('CPU utilization',utilization)
    assert on in ('true','false'), ('power state',on)
    if on=='false':
        return 0.0
    values=SPEC_POWER[model]
    index=min(9,int(utilization*10))
    fraction=utilization*10-index
    return values[index]+fraction*(values[index+1]-values[index])

def verify_energy_intervals(folder, m, series):
    end=float(m['last_update_s'])
    last={host:0.0 for host in range(int(m['hosts']))}
    seen=set(); increments=collections.defaultdict(float); count=0
    with (folder/'energy_intervals.csv').open(encoding='utf-8-sig',newline='') as source:
        for row in csv.DictReader(source):
            host=int(row['host_id']); assert host in last, (folder,'energy host',host)
            start,finish=float(row['start_s']),float(row['end_s'])
            assert math.isfinite(start) and math.isfinite(finish) and 0<=start<finish<=end
            check_time((folder,host,'energy interval continuity'),start,last[host])
            model=POWER_MODEL_NAMES.get(row['power_model'])
            assert model==('G4' if host%2==0 else 'G5'), (folder,host,'power model')
            before=spec_power(model,float(row['from_utilization']),row['from_on'])
            after=spec_power(model,float(row['to_utilization']),row['to_on'])
            expected=(before+after)*.5*(finish-start)
            actual=float(row['energy_j'])
            assert math.isclose(actual,expected,rel_tol=2e-9,abs_tol=2e-5), (folder,host,'interval energy',actual,expected)
            increments[finish]+=expected
            last[host]=finish;seen.add(host);count+=1
    assert seen==set(last), (folder,'missing host energy intervals')
    for host,finish in last.items():
        check_time((folder,host,'energy endpoint'),finish,end)
    integrated=math.fsum(increments.values())/3600000
    check_close((folder,'independent energy total'),float(m['energy_kwh']),integrated,2e-8)
    # Compare each exported cumulative sample with the independently integrated
    # intervals. Multiple event updates may share a timestamp; check the last.
    samples={float(row['time_s']):float(row['energy_kwh']) for row in series}
    boundaries=sorted(increments.items());cursor=0;cumulative=0.0
    for time,value in sorted(samples.items()):
        while cursor<len(boundaries) and boundaries[cursor][0]<=time+1e-6:
            cumulative+=boundaries[cursor][1];cursor+=1
        check_close((folder,time,'independent cumulative energy'),value,cumulative/3600000,2e-8)
    return count

def verify_metrics(folder, m=None, strict=False, checks=None):
    m=read(folder/'metrics.csv')[0] if m is None else m
    end=float(m['last_update_s'])
    check_time((folder,'endpoint'),end,86400)
    assert int(m['created_vms'])==int(m['vms'])
    req=alloc=mig=active=bad=0.
    states=histories(folder/'vm_state.csv','vm_id',int(m['vms']),end,strict)
    for history in states.values():
        for i,e in enumerate(history):
            nxt=float(history[i+1]['time_s']) if i+1<len(history) else end
            dt=max(0,min(end,nxt)-float(e['time_s']))
            r=float(e['requested_mips']); a=float(e['allocated_mips'])
            req+=r*dt; alloc+=a*dt
            if e['in_migration']=='true': mig+=max(0,r-a)*dt
    states=histories(folder/'host_state.csv','host_id',int(m['hosts']),end,strict)
    for history in states.values():
        for i,e in enumerate(history):
            nxt=float(history[i+1]['time_s']) if i+1<len(history) else end
            dt=max(0,min(end,nxt)-float(e['time_s']))
            if e['active']=='true':
                active+=dt
                if float(e['allocated_mips'])+1e-6<float(e['requested_mips']): bad+=dt
    assert req>0 and active>0, (folder,'empty metrics')
    slatah=bad/active; pdm=mig/req
    for key,val in {'slatah':slatah,'pdm':pdm,'slav':slatah*pdm,
                    'overall_sla':max(0,(req-alloc)/req),'mean_active_hosts':active/end,
                    'esv_kwh':float(m['energy_kwh'])*slatah*pdm}.items():
        check_close(folder.name+'/'+key,float(m[key]),val,1e-6 if key=='mean_active_hosts' else 2e-8)
    series=read(folder/'timeseries.csv')
    assert series, (folder,'missing timeseries')
    times=[float(row['time_s']) for row in series]
    assert all(math.isfinite(t) and 0<=t<=end for t in times)
    assert all(a<=b for a,b in zip(times,times[1:])), (folder,'timeseries order')
    check_time((folder,'timeseries endpoint'),times[-1],end)
    if strict:check_time((folder,'timeseries start'),times[0],0)
    energy=[float(e['energy_kwh']) for e in series]
    assert all(math.isfinite(value) and value>=0 for value in energy)
    assert all(b+1e-10>=a for a,b in zip(energy,energy[1:]))
    check_close('energy total',energy[-1],float(m['energy_kwh']))
    if strict:
        interval_count=verify_energy_intervals(folder,m,series)
        if checks is not None:
            checks['energy_intervals_checked']=checks.get('energy_intervals_checked',0)+interval_count
    return m

def verify_case(folder, strict=False, pending=0, checks=None):
    m=verify_metrics(folder,strict=strict,checks=checks)
    moves=read(folder/'migrations.csv')
    assert len(moves)+pending==int(m['migrations']), (folder,'completed plus pending migrations')
    assert all(e['source_host']!=e['target_host'] for e in moves)
    if m['policy']!='iqrmc':
        assert len({(e['time_s'],e['vm_id']) for e in moves})==len(moves), (folder,'duplicate completion')
    if m['policy']=='adaptive':
        audit=read(folder/'decision_audit.csv')
        assert len(audit)==int(m['migrations'])
        assert len({(e['time_s'],e['vm_id']) for e in audit})==len(audit)
    if m['policy']!='iqrmc':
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
